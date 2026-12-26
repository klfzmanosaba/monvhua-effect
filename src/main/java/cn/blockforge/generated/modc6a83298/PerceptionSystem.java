/*
 * hiromagic - a Minecraft Fabric witch-magic mod.
 * Copyright (C) 2026 HanMoShuangSheng (寒墨霜笙)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.blockforge.generated.modc6a83298;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 感知魔法（需 Perception 标签）的服务端实现。两个能力各自独立开关，共用一条能量槽（上限 1000）。
 *
 * 能力一"模糊感知"：范围内目标在持有者屏幕上出现紫色方块标记（视野内在目标身上，
 *                视野外在准星周围的方位环上；无视墙体，仅持有者可见）。
 * 能力二"魔女之息"：给范围内目标挂"既视感"效果——被盯的玩家会收到动作栏提示
 *                "你感到什么东西正在注视着你"；带 Perception 标签的玩家能看到
 *                目标的发光轮廓（原版发光管线，无视墙体），没标签的人什么都看不到。
 *
 * 分数（monvhua）分 6 档决定范围、每秒消耗与每秒回复；MonvhuaFull（创造视为拥有）
 * 则范围不限、且不消耗能量。能量被彻底抽干后进入锁定，回满 1000 之前任何能力都开不了。
 * 为方便单人测试，能力一/二除了玩家还会感知坚守者、凋零骷髅、嘎吱怪；
 * 处于创造或旁观模式的玩家感知不到（不出标记、不给轮廓、也不挂既视感）。
 */
public final class PerceptionSystem {
    public static final String PERCEPTION_TAG = "Perception";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    public static final String FULL_TAG = "MonvhuaFull";
    /** 能量抽干后的锁定标记（写进玩家数据，重启服务器也不会被绕过）。 */
    public static final String DEPLETED_TAG = GeneratedMod.MOD_ID + ".perception_depleted";
    public static final String PERCEPTION_ACTIVE = GeneratedMod.MOD_ID + ".perception_active";
    /** 记住当前选中的能力（1~2），与其他魔法一样落在记分板上。 */
    public static final String SELECTED_OBJECTIVE = "hiromagic_ptl";
    /** 能量槽存档：掉线/重启不会白给一管新能量。 */
    public static final String ENERGY_OBJECTIVE = "hiromagic_pe";

    public static final int ABILITY_COUNT = 2;
    public static final int ENERGY_MAX = 1000;
    /** 能量收支按"每秒"结算，正好对上用户给的每秒回复/每秒消耗数值。 */
    private static final int ENERGY_INTERVAL = 20;
    /** 目标清单每 4 tick 重扫一次（0.2 秒），标记位置由客户端按实体实时插值。 */
    private static final int TARGET_INTERVAL = 4;
    /** 既视感持续时间：能力开着就每轮刷新（不会掉），关掉后 4 秒内自然消失。 */
    private static final int DEJA_VU_DURATION = 80;
    /** 剩余时长低于这个值才续期：省掉每 4 tick 一次的重复效果包。 */
    private static final int DEJA_VU_REFRESH_AFTER = 40;
    /** MonvhuaFull 的"无距离限制"实现上限：再远就没人能看到了，扫描成本也扛不住。 */
    private static final int UNLIMITED_RANGE = 256;
    private static final int MAX_TARGETS = 96;

    /** 档位：0 = 基础，1 = 分数≥25，2 = ≥45，3 = ≥60，4 = ≥70，5 = ≥80。 */
    private static final int[] REGEN = {10, 10, 20, 30, 40, 50};
    private static final int[] RANGE_1 = {15, 20, 25, 30, 40, 60};
    private static final int[] COST_1 = {50, 50, 40, 40, 25, 10};
    private static final int[] RANGE_2 = {10, 10, 15, 20, 25, 45};
    private static final int[] COST_2 = {100, 100, 80, 50, 50, 25};
    /** 解锁所需分数：能力一 0，能力二 25。 */
    private static final int[] UNLOCK_SCORE = {0, 25};

    private static final Map<UUID, Integer> SELECTED_MEMORY = new HashMap<>();
    private static final Map<UUID, Integer> ENERGY = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    private static final Map<UUID, Integer> LAST_TARGET_MASK = new HashMap<>();
    private static int tickCounter;

    private PerceptionSystem() {
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        tickCounter++;
        boolean settle = tickCounter % ENERGY_INTERVAL == 0;
        boolean rescan = tickCounter % TARGET_INTERVAL == 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            int remembered = LAST_TARGET_MASK.getOrDefault(uuid, 0);
            if (!player.getTags().contains(PERCEPTION_TAG)) {
                // 没有标签：能力全停、目标清单清空（能量缓存留着，重新拿到标签不会白给一管新的）
                if (activeMask(player) != 0) stopAll(player, "感知魔法已失效", true);
                else if (remembered != 0) syncTargets(player);
                syncIfChanged(player);
                continue;
            }
            if ((player.getTags().contains(SILENCED_TAG) || player.isSpectator())
                && activeMask(player) != 0) {
                // 旁观者同款处理（本 bug 修复）：开关静默解除，旁观期间不再照单计费
                if (player.getTags().contains(SILENCED_TAG)) stopAll(player, "感知魔法已被沉默", true);
                else stopAll(player, null, false);
            }
            if (settle) settleEnergy(player);
            int mask = activeMask(player);
            // 只在"有目标要维护"或"清单刚变化"时发包，别让挂机的人每 4 tick 收一份空包
            if ((mask != 0 && rescan) || mask != remembered) syncTargets(player);
            syncIfChanged(player);
        }
    }

    public static void onJoin(ServerPlayer player) {
        // 能力三"通透世界"已按用户要求整体移除：清掉旧档里可能残留的开启标签
        player.getTags().removeIf(tag -> tag.startsWith(PERCEPTION_ACTIVE + ":")
            && !tag.equals(activeTag(1)) && !tag.equals(activeTag(2)));
        SELECTED_MEMORY.put(player.getUUID(), selected(player));
        ENERGY.put(player.getUUID(), loadEnergy(player));
        sync(player);
        syncTargets(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        SELECTED_MEMORY.remove(uuid);
        ENERGY.remove(uuid);
        LAST_SYNCED.remove(uuid);
        LAST_TARGET_MASK.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态，能量本身存在记分板里，不靠这些。 */
    public static void resetTransient() {
        SELECTED_MEMORY.clear();
        ENERGY.clear();
        LAST_SYNCED.clear();
        LAST_TARGET_MASK.clear();
        tickCounter = 0;
    }

    // ---------------------------------------------------------------- 开关与选择

    /** 释放魔法键开/关当前选中的能力（客户端只在手持感知魔法书时才发这个包）。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.PERCEPTION_ITEM)) return;
        if (ability < 1 || ability > ABILITY_COUNT) return;
        if (!player.getTags().contains(PERCEPTION_TAG)) {
            GeneratedMod.feedback(player, "感知魔法需要 Perception 标签", false);
            return;
        }
        String tag = activeTag(ability);
        if (player.getTags().contains(SILENCED_TAG)) {
            if (player.getTags().contains(tag)) stopAll(player, "感知魔法已被沉默", true);
            else GeneratedMod.feedback(player, "感知魔法已被沉默", false);
            sync(player);
            return;
        }
        if (!isUnlocked(player, ability)) {
            setSelected(player, ability);
            GeneratedMod.feedback(player, abilityName(ability) + "尚未解锁：需要 monvhua 分数 "
                + UNLOCK_SCORE[ability - 1], false);
            sync(player);
            return;
        }
        if (isDepleted(player)) {
            GeneratedMod.feedback(player, "感知能量已耗尽，回满之前无法使用（" + energy(player) + "/"
                + ENERGY_MAX + "）", false);
            return;
        }
        setSelected(player, ability);
        if (player.getTags().contains(tag)) {
            player.getTags().remove(tag);
            GeneratedMod.feedback(player, "已关闭：" + abilityName(ability), false);
        } else {
            player.addTag(tag);
            GeneratedMod.feedback(player, "已启用：" + abilityName(ability) + describe(ability, player), true);
        }
        sync(player);
        syncTargets(player);
    }

    /** 轮盘选中（不改变开关状态）：只记住选择并把实际数值回给客户端。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability < 1 || ability > ABILITY_COUNT) return;
        if (!canUse(player) || !isUnlocked(player, ability)) {
            sync(player);
            return;
        }
        setSelected(player, ability);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.45f);
        sync(player);
    }

    private static void stopAll(ServerPlayer player, String message, boolean announce) {
        boolean any = activeMask(player) != 0;
        player.getTags().removeIf(tag -> tag.startsWith(PERCEPTION_ACTIVE + ":"));
        if (any && announce) GeneratedMod.feedback(player, message, false);
        sync(player);
        syncTargets(player);
    }

    public static boolean canUse(Player player) {
        // 旁观者模式一律不能用（与怪力同款 bug 修复）
        return player.getTags().contains(PERCEPTION_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    public static boolean isActive(Player player, int ability) {
        return player.getTags().contains(activeTag(ability));
    }

    private static String activeTag(int ability) {
        return PERCEPTION_ACTIVE + ":" + ability;
    }

    // ---------------------------------------------------------------- 分数档位

    /** 创造模式按满分（80+）处理，方便单人测试整套感知。 */
    private static int score(Player player) {
        return player.getAbilities().instabuild ? 100 : GeneratedMod.score(player, "monvhua");
    }

    private static int tier(Player player) {
        int score = score(player);
        if (score >= 80) return 5;
        if (score >= 70) return 4;
        if (score >= 60) return 3;
        if (score >= 45) return 2;
        if (score >= 25) return 1;
        return 0;
    }

    private static boolean hasFull(Player player) {
        return player.getAbilities().instabuild || player.getTags().contains(FULL_TAG);
    }

    private static boolean isUnlocked(Player player, int ability) {
        if (ability < 1 || ability > ABILITY_COUNT) return false;
        if (player.getAbilities().instabuild) return true;
        return score(player) >= UNLOCK_SCORE[ability - 1];
    }

    /** 本档范围（格）。MonvhuaFull 时按"不限"处理。 */
    private static int range(Player player, int ability) {
        if (hasFull(player)) return UNLIMITED_RANGE;
        int tier = tier(player);
        return switch (ability) {
            case 2 -> RANGE_2[tier];
            default -> RANGE_1[tier];
        };
    }

    /** 本档每秒消耗。MonvhuaFull 时为 0（不消耗能量）。 */
    private static int costPerSecond(Player player, int ability) {
        if (hasFull(player)) return 0;
        int tier = tier(player);
        return switch (ability) {
            case 2 -> COST_2[tier];
            default -> COST_1[tier];
        };
    }

    /** 界面文案：范围与消耗（发给客户端用于轮盘/HUD 显示，-1 表示不限）。 */
    private static int displayRange(Player player, int ability) {
        return hasFull(player) ? -1 : range(player, ability);
    }

    private static String describe(int ability, Player player) {
        String range = hasFull(player) ? "不限" : range(player, ability) + " 格";
        String cost = hasFull(player) ? "不耗能量" : costPerSecond(player, ability) + " 能量/秒";
        return "（范围 " + range + "，消耗 " + cost + "）";
    }

    static String abilityName(int ability) {
        return switch (ability) {
            case 2 -> "魔女之息";
            default -> "模糊感知";
        };
    }

    // ---------------------------------------------------------------- 能量

    private static int energy(Player player) {
        Integer cached = ENERGY.get(player.getUUID());
        if (cached != null) return cached;
        // 中途才拿到 Perception 标签（/tag 命令、别的模组给的）：直接读存档，不给白送的满能量
        if (player instanceof ServerPlayer serverPlayer) {
            int loaded = loadEnergy(serverPlayer);
            ENERGY.put(player.getUUID(), loaded);
            return loaded;
        }
        return ENERGY_MAX;
    }

    private static boolean isDepleted(Player player) {
        return player.getTags().contains(DEPLETED_TAG);
    }

    /** 读存档里的能量：没写过（新玩家/记分板缺失）就按满的算，被锁定的人保持原样。 */
    private static int loadEnergy(ServerPlayer player) {
        int stored = GeneratedMod.score(player, ENERGY_OBJECTIVE);
        if (stored < 0) stored = 0;
        if (stored > ENERGY_MAX) stored = ENERGY_MAX;
        if (stored == 0 && !isDepleted(player)) return ENERGY_MAX;
        return stored;
    }

    /** 每秒结算一次：开着能力只出不进，全关着才回复；抽干即锁定，回满才解锁。 */
    private static void settleEnergy(ServerPlayer player) {
        int mask = activeMask(player);
        int value = energy(player);

        if (hasFull(player)) {
            // 满标签：不消耗能量，顺带把槽位保持在全满，界面不会显示一半
            value = ENERGY_MAX;
            player.getTags().remove(DEPLETED_TAG);
        } else if (mask != 0) {
            int cost = 0;
            for (int ability = 1; ability <= ABILITY_COUNT; ability++) {
                if ((mask & (1 << ability)) != 0) cost += costPerSecond(player, ability);
            }
            value = Mth.clamp(value - cost, 0, ENERGY_MAX);
        } else {
            value = Math.min(ENERGY_MAX, value + REGEN[tier(player)]);
        }

        ENERGY.put(player.getUUID(), value);
        GeneratedMod.setScore(player, ENERGY_OBJECTIVE, value);

        if (value == 0 && !hasFull(player) && !isDepleted(player)) {
            player.addTag(DEPLETED_TAG);
            stopAll(player, "感知能量耗尽，回满之前无法使用任何能力", true);
        } else if (!hasFull(player) && value >= ENERGY_MAX && isDepleted(player)) {
            player.getTags().remove(DEPLETED_TAG);
            GeneratedMod.feedback(player, "感知能量已回满，可以重新使用能力", true);
        }
    }

    // ---------------------------------------------------------------- 目标扫描

    /**
     * 按当前开启的能力扫描目标，一次发包把两种视觉效果需要的清单一起给客户端。
     * 能力一/二只锁定玩家（创造/旁观免疫）+ 坚守者 + 凋零骷髅 + 嘎吱怪（方便单人测试）。
     */
    private static void syncTargets(ServerPlayer player) {
        int mask = activeMask(player);
        LAST_TARGET_MASK.put(player.getUUID(), mask);
        if (mask == 0 || !(player.level() instanceof ServerLevel world)) {
            ServerPlayNetworking.send(player, new PerceptionTargetsPayload(
                new int[0], new double[0], new double[0], new double[0], new int[0]));
            return;
        }

        int r1 = (mask & (1 << 1)) != 0 ? range(player, 1) : 0;
        int r2 = (mask & (1 << 2)) != 0 ? range(player, 2) : 0;
        int maxRange = Math.max(r1, r2);
        if (maxRange <= 0) {
            ServerPlayNetworking.send(player, new PerceptionTargetsPayload(
                new int[0], new double[0], new double[0], new double[0], new int[0]));
            return;
        }

        AABB area = new AABB(player.getX() - maxRange, player.getY() - maxRange, player.getZ() - maxRange,
            player.getX() + maxRange, player.getY() + maxRange, player.getZ() + maxRange);
        // 玩家单独走服务器玩家列表直扫：多人服务器上"能不能感知到朋友"就取决于这一步，
        // 不依赖类型扫描对玩家实体的处理细节；生物仍走类型扫描，并把玩家排除避免重复。
        List<LivingEntity> found = new ArrayList<>();
        for (ServerPlayer other : world.players()) {
            if (other != player && other.isAlive() && player.distanceToSqr(other) <= (double) maxRange * maxRange) {
                found.add(other);
            }
        }
        found.addAll(world.getEntitiesOfClass(LivingEntity.class, area,
            entity -> entity != player && !(entity instanceof Player) && entity.isAlive()));
        found.sort(Comparator.comparingDouble(player::distanceToSqr));

        List<int[]> ids = new ArrayList<>();
        List<Double> xs = new ArrayList<>();
        List<Double> ys = new ArrayList<>();
        List<Double> zs = new ArrayList<>();
        List<Integer> flags = new ArrayList<>();
        double limit1 = (double) r1 * r1;
        double limit2 = (double) r2 * r2;

        for (LivingEntity entity : found) {
            if (ids.size() >= MAX_TARGETS) break;
            double distance = player.distanceToSqr(entity);
            int bits = 0;
            boolean tracked = isTrackedTarget(entity);
            if (r1 > 0 && tracked && distance <= limit1) bits |= PerceptionTargetsPayload.FLAG_MARKER;
            if (r2 > 0 && tracked && distance <= limit2) {
                bits |= PerceptionTargetsPayload.FLAG_OUTLINE;
                applyDejaVu(entity);
            }
            if (bits == 0) continue;
            ids.add(new int[]{entity.getId()});
            xs.add(entity.getX());
            ys.add(entity.getY(0.55));
            zs.add(entity.getZ());
            flags.add(bits);
        }

        int[] idArray = new int[ids.size()];
        double[] xArray = new double[ids.size()];
        double[] yArray = new double[ids.size()];
        double[] zArray = new double[ids.size()];
        int[] flagArray = new int[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            idArray[i] = ids.get(i)[0];
            xArray[i] = xs.get(i);
            yArray[i] = ys.get(i);
            zArray[i] = zs.get(i);
            flagArray[i] = flags.get(i);
        }
        ServerPlayNetworking.send(player, new PerceptionTargetsPayload(idArray, xArray, yArray, zArray, flagArray));
    }

    /**
     * 能力二"魔女之息"：给被注视的目标挂"既视感"。
     * 效果本身没有属性，只是把"正在被感知"这件事同步到所有客户端；
     * 带 Perception 标签的玩家客户端会把带该效果的实体按原版发光管线画出轮廓
     * （MinecraftClientGlowMixin），被挂的人自己看不到轮廓，但会收到动作栏提示。
     */
    private static void applyDejaVu(LivingEntity entity) {
        MobEffectInstance existing = entity.getEffect(GeneratedMod.DEJA_VU);
        if (existing != null && existing.getDuration() > DEJA_VU_REFRESH_AFTER) return;
        boolean firstTime = existing == null;
        entity.addEffect(new MobEffectInstance(
            GeneratedMod.DEJA_VU, DEJA_VU_DURATION, 0, false, false, true));
        if (firstTime && entity instanceof ServerPlayer watched) {
            // 只对新被盯上的人发一次提示（效果期间不重复刷屏）
            watched.displayClientMessage(Component.literal("你感到什么东西正在注视着你"), true);
        }
    }

    /** 玩家（只允许服务器权威的生存/冒险模式），以及为单人测试放行的三种怪：坚守者、凋零骷髅、嘎吱怪。 */
    private static boolean isTrackedTarget(LivingEntity entity) {
        if (entity instanceof ServerPlayer target) {
            // 不再用能力字段猜模式：直接读取服务端游戏模式，避免正常生存玩家被误判成免疫目标。
            GameType gameMode = target.gameMode();
            return gameMode == GameType.SURVIVAL || gameMode == GameType.ADVENTURE;
        }
        return entity.getType() == EntityType.WARDEN
            || entity.getType() == EntityType.WITHER_SKELETON
            || entity.getType() == EntityType.CREAKING;
    }

    // ---------------------------------------------------------------- 选择与同步

    private static int selected(Player player) {
        int stored = GeneratedMod.score(player, SELECTED_OBJECTIVE);
        if (stored >= 1 && stored <= ABILITY_COUNT) return stored;
        return SELECTED_MEMORY.getOrDefault(player.getUUID(), 1);
    }

    private static void setSelected(ServerPlayer player, int ability) {
        GeneratedMod.setScore(player, SELECTED_OBJECTIVE, ability);
        SELECTED_MEMORY.put(player.getUUID(), ability);
    }

    /** 位掩码：bit N 为 1 = 能力 N 正在运行（两个能力可以同时开）。 */
    private static int activeMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= ABILITY_COUNT; ability++) {
            if (player.getTags().contains(activeTag(ability))) mask |= 1 << ability;
        }
        return mask;
    }

    /** 位掩码：bit N 为 1 = 能力 N 已按分数解锁（客户端轮盘据此压暗槽位）。 */
    private static int unlockedMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= ABILITY_COUNT; ability++) {
            if (isUnlocked(player, ability)) mask |= 1 << ability;
        }
        return mask;
    }

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 Perception 标签；2 = 被沉默；3 = 旁观者（与客户端 GeneratedModClient.REASON_* 对应）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(PERCEPTION_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    private static void syncIfChanged(ServerPlayer player) {
        String key = stateKey(player);
        if (!key.equals(LAST_SYNCED.get(player.getUUID()))) sync(player, key);
    }

    private static void sync(ServerPlayer player) {
        sync(player, stateKey(player));
    }

    private static void sync(ServerPlayer player, String key) {
        LAST_SYNCED.put(player.getUUID(), key);
        int mask = activeMask(player);
        ServerPlayNetworking.send(player, new PerceptionStatePayload(
            canUse(player), player.getTags().contains(PERCEPTION_TAG),
            blockReason(player), selected(player), mask, unlockedMask(player),
            energy(player), ENERGY_MAX, isDepleted(player),
            displayRange(player, 1), displayRange(player, 2),
            costPerSecond(player, 1), costPerSecond(player, 2),
            hasFull(player) ? 0 : REGEN[tier(player)]));
    }

    private static String stateKey(ServerPlayer player) {
        return canUse(player) + ":" + player.getTags().contains(PERCEPTION_TAG)
            + ":" + blockReason(player) + ":" + selected(player) + ":" + activeMask(player)
            + ":" + energy(player) + ":" + isDepleted(player) + ":" + tier(player) + ":" + hasFull(player);
    }
}
