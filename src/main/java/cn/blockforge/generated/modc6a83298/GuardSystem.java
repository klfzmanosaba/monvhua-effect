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
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "看守"魔法（guard 标签触发）的服务端实现。原版附魔书外观，四个主动技能 + 一个被动。
 *
 * 能力一"残骸之力"：无 CD，魔法键开关；开着就持续力量 3（完全照怪力能力一的写法）。
 * 能力二"追猎"：无 CD，魔法键开关；开着就持续速度 1。
 * 能力三"极速追杀"：CD 20 秒，魔法键启动；最长 10 秒的速度 3，期间可再按主动关闭，
 *                  无论主动关还是自然结束都进入 20 秒冷却。
 * 能力四"监管"：CD 20 秒，魔法键启动；最长 3 秒把附近带 player 身份（生存/冒险）的玩家
 *               用紫色方块标记钉在屏幕上（直接套用感知能力一的标记管线，但不碰能量那套）。
 * 被动"残骸之躯"：带 guard 标签就常驻抗性 1、生命恢复 3、生命提升 5。
 * 沉默规则与别的魔法不同：被 Silenced 只暂停"生命恢复 3"，四个主动技能照常可用。
 *
 * 能力开关状态存命令标签（可脱手持续、重登不丢），计时与冷却存内存（与其他魔法一致）。
 */
public final class GuardSystem {
    /** 与怪力里"抱起免挣扎"用的是同一个标签串，避免两处拼写分叉。 */
    public static final String GUARD_TAG = PowerSystem.GUARD_TAG;
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    public static final String GUARD_ACTIVE = GeneratedMod.MOD_ID + ".guard_active";
    /** 记住当前选中的技能（1~4），与其他魔法一样落在记分板上。 */
    public static final String SELECTED_OBJECTIVE = "hiromagic_gsl";

    public static final int ABILITY_COUNT = 4;
    /** 极速追杀：最长 10 秒，结束（主动/自然）后冷却 20 秒。 */
    private static final int PURSUIT_MAX_TICKS = 200;
    private static final int PURSUIT_COOLDOWN_TICKS = 400;
    /** 监管：最长 3 秒，结束（主动/自然）后冷却 20 秒。 */
    private static final int WATCH_MAX_TICKS = 60;
    private static final int WATCH_COOLDOWN_TICKS = 400;
    /** 监管的追踪半径（格）：感知能力一按分数分档，看守没有分数体系，定死一个"附近"。 */
    private static final double WATCH_RANGE = 30.0;
    /** 目标清单每 4 tick 重扫一次，标记位置由客户端按实体实时插值（同感知）。 */
    private static final int TARGET_INTERVAL = 4;

    /** 效果等级：显示名 = 等级，原版 amplifier = 等级 - 1。 */
    private static final int STRENGTH_LEVEL = 2;   // 力量 3
    private static final int SPEED_LEVEL_1 = 0;    // 速度 1
    private static final int SPEED_LEVEL_3 = 2;    // 速度 3
    private static final int PASSIVE_RESIST = 0;   // 抗性 1
    private static final int PASSIVE_REGEN = 2;    // 生命恢复 3
    private static final int PASSIVE_HEALTH = 4;   // 生命提升 5

    private static final Map<UUID, Integer> SELECTED_MEMORY = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    private static final Map<UUID, Integer> PURSUIT_TICKS = new HashMap<>();
    private static final Map<UUID, Integer> PURSUIT_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Integer> WATCH_TICKS = new HashMap<>();
    private static final Map<UUID, Integer> WATCH_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Integer> LAST_TARGET_MASK = new HashMap<>();
    private static int tickCounter;

    private GuardSystem() {
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        tickCounter++;
        PURSUIT_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        PURSUIT_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);
        WATCH_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        WATCH_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            if (!player.getTags().contains(GUARD_TAG)) {
                // 失去标签：被动连同全部技能效果当场收回（冷却不清，按"结束"算）
                deactivateAll(player);
                syncIfChanged(player);
                continue;
            }
            if (!player.isAlive()) {
                // 死亡：技能按"结束"处理并进冷却，被动的效果原版已经摘掉
                stopPursuit(player, "极速追杀随死亡结束", true, true);
                stopWatch(player, "监管扫描随死亡结束", true, true);
                PURSUIT_TICKS.remove(uuid);
                WATCH_TICKS.remove(uuid);
                syncIfChanged(player);
                continue;
            }
            if (player.isSpectator()) {
                // 本 bug 修复：旁观者不挂看守技能（开关留着，切回来照常），扫描停摆、不空转计时。
                // 残留的魔法效果也当场摘掉（被动抗性/回血/生命提升 + 力量/速度），
                // 只摘带"看守魔法指纹"（ambient=true）的那份，玩家自己喝药获得的不受牵连。
                if (hasActive(player, 3)) stopPursuit(player, null, false, false);
                if (hasActive(player, 4)) stopWatch(player, null, false, false);
                removeAmbient(player, MobEffects.STRENGTH);
                removeAmbient(player, MobEffects.SPEED);
                removeAmbient(player, MobEffects.RESISTANCE);
                removeAmbient(player, MobEffects.REGENERATION);
                removeAmbient(player, MobEffects.HEALTH_BOOST);
                PURSUIT_TICKS.remove(uuid);
                WATCH_TICKS.remove(uuid);
                syncIfChanged(player);
                continue;
            }
            // 被动"残骸之躯"：沉默只掐掉生命恢复那一条，抗性与生命提升照挂
            applyEffect(player, MobEffects.RESISTANCE, PASSIVE_RESIST);
            if (player.getTags().contains(SILENCED_TAG)) {
                removeAmbient(player, MobEffects.REGENERATION);
            } else {
                applyEffect(player, MobEffects.REGENERATION, PASSIVE_REGEN);
            }
            applyEffect(player, MobEffects.HEALTH_BOOST, PASSIVE_HEALTH);

            if (hasActive(player, 1)) {
                applyEffect(player, MobEffects.STRENGTH, STRENGTH_LEVEL);
            } else {
                removeAmbient(player, MobEffects.STRENGTH);
            }
            // 速度与追猎的优先级：极速追杀在场时速度 3 说话；它一结束，
            // 追猎还开着就当场把速度 1 补回来（stopPursuit 只摘速度 3 那份）
            if (hasActive(player, 3)) {
                int elapsed = PURSUIT_TICKS.getOrDefault(uuid, 0) + 1;
                PURSUIT_TICKS.put(uuid, elapsed);
                applyEffect(player, MobEffects.SPEED, SPEED_LEVEL_3);
                if (elapsed > PURSUIT_MAX_TICKS) {
                    stopPursuit(player, "极速追杀时间结束", true, true);
                }
            } else {
                PURSUIT_TICKS.remove(uuid);
                if (hasActive(player, 2)) {
                    applyEffect(player, MobEffects.SPEED, SPEED_LEVEL_1);
                }
            }

            boolean watching = hasActive(player, 4);
            if (watching) {
                int elapsed = WATCH_TICKS.getOrDefault(uuid, 0) + 1;
                WATCH_TICKS.put(uuid, elapsed);
                if (tickCounter % TARGET_INTERVAL == 0) syncTargets(player);
                if (elapsed > WATCH_MAX_TICKS) {
                    stopWatch(player, "监管扫描结束", true, true);
                }
            } else {
                WATCH_TICKS.remove(uuid);
                if (LAST_TARGET_MASK.getOrDefault(uuid, 0) != 0) syncTargets(player);
            }
            syncIfChanged(player);
        }
    }

    public static void onJoin(ServerPlayer player) {
        SELECTED_MEMORY.put(player.getUUID(), selected(player));
        LAST_TARGET_MASK.remove(player.getUUID());
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        SELECTED_MEMORY.remove(uuid);
        LAST_SYNCED.remove(uuid);
        PURSUIT_TICKS.remove(uuid);
        PURSUIT_COOLDOWNS.remove(uuid);
        WATCH_TICKS.remove(uuid);
        WATCH_COOLDOWNS.remove(uuid);
        LAST_TARGET_MASK.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态；开关状态在命令标签里，随存档走。 */
    public static void resetTransient() {
        SELECTED_MEMORY.clear();
        LAST_SYNCED.clear();
        PURSUIT_TICKS.clear();
        PURSUIT_COOLDOWNS.clear();
        WATCH_TICKS.clear();
        WATCH_COOLDOWNS.clear();
        LAST_TARGET_MASK.clear();
        tickCounter = 0;
    }

    // ---------------------------------------------------------------- 开关与选择

    /** 释放魔法键按下沿（手持看守魔法书时由客户端发来）：按选中的技能分流。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.GUARD_ITEM)) return;
        if (ability < 1 || ability > ABILITY_COUNT) return;
        if (!player.getTags().contains(GUARD_TAG)) {
            GeneratedMod.feedback(player, "看守魔法需要 guard 标签", false);
            return;
        }
        setSelected(player, ability);
        switch (ability) {
            case 1 -> togglePersistent(player, MobEffects.STRENGTH, STRENGTH_LEVEL,
                "残骸之力", "力量 3");
            case 2 -> togglePersistent(player, MobEffects.SPEED, SPEED_LEVEL_1,
                "追猎", "速度 1");
            case 3 -> {
                if (hasActive(player, 3)) {
                    stopPursuit(player, "已主动关闭：极速追杀", true, true);
                } else if (PURSUIT_COOLDOWNS.containsKey(player.getUUID())) {
                    GeneratedMod.feedback(player, "极速追杀冷却中：还要 "
                        + Mth.ceil(PURSUIT_COOLDOWNS.get(player.getUUID()) / 20.0f) + " 秒", false);
                } else {
                    player.addTag(GUARD_ACTIVE + ":3");
                    PURSUIT_TICKS.put(player.getUUID(), 0);
                    applyEffect(player, MobEffects.SPEED, SPEED_LEVEL_3);
                    GeneratedMod.feedback(player, "已启用：极速追杀（速度 3，最长 10 秒）", true);
                }
            }
            case 4 -> {
                if (hasActive(player, 4)) {
                    stopWatch(player, "已主动关闭：监管", true, true);
                } else if (WATCH_COOLDOWNS.containsKey(player.getUUID())) {
                    GeneratedMod.feedback(player, "监管冷却中：还要 "
                        + Mth.ceil(WATCH_COOLDOWNS.get(player.getUUID()) / 20.0f) + " 秒", false);
                } else {
                    player.addTag(GUARD_ACTIVE + ":4");
                    WATCH_TICKS.put(player.getUUID(), 0);
                    syncTargets(player);
                    GeneratedMod.feedback(player, "已启用：监管（3 秒追踪附近玩家）", true);
                }
            }
            default -> { }
        }
        sync(player);
    }

    /** 轮盘选中（不改变开关状态）：只记住选择并把实际数值回给客户端。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability < 1 || ability > ABILITY_COUNT) return;
        if (!player.getTags().contains(GUARD_TAG)) {
            sync(player);
            return;
        }
        setSelected(player, ability);
        player.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
            net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.0f);
        sync(player);
    }

    /** 能力一/二：开关型，照怪力能力一的写法——标签在就每 tick 续效果，关掉就摘。 */
    private static void togglePersistent(ServerPlayer player, Holder<MobEffect> effect,
                                         int amplifier, String name, String effectLabel) {
        String tag = GUARD_ACTIVE + ":" + (effect == MobEffects.STRENGTH ? 1 : 2);
        boolean enabled = player.getTags().contains(tag);
        if (enabled) {
            player.getTags().remove(tag);
            removeAmbient(player, effect);
            GeneratedMod.feedback(player, "已关闭：" + name, false);
        } else {
            player.addTag(tag);
            applyEffect(player, effect, amplifier);
            GeneratedMod.feedback(player, "已启用：" + name + "（" + effectLabel + "）", true);
        }
    }

    private static void stopPursuit(ServerPlayer player, String message, boolean announce, boolean startCooldown) {
        boolean was = player.getTags().remove(GUARD_ACTIVE + ":3");
        PURSUIT_TICKS.remove(player.getUUID());
        // 只摘"看守魔法指纹"那份速度（ambient=true）；能力二还开着的话下一 tick 自动补速度 1
        MobEffectInstance speed = player.getEffect(MobEffects.SPEED);
        if (speed != null && speed.isAmbient() && speed.getAmplifier() >= SPEED_LEVEL_3) {
            player.removeEffect(MobEffects.SPEED);
        }
        if (was && startCooldown) PURSUIT_COOLDOWNS.put(player.getUUID(), PURSUIT_COOLDOWN_TICKS);
        if (announce) GeneratedMod.feedback(player, message, false);
    }

    private static void stopWatch(ServerPlayer player, String message, boolean announce, boolean startCooldown) {
        boolean was = player.getTags().remove(GUARD_ACTIVE + ":4");
        WATCH_TICKS.remove(player.getUUID());
        if (was && startCooldown) WATCH_COOLDOWNS.put(player.getUUID(), WATCH_COOLDOWN_TICKS);
        if (was) syncTargets(player);
        if (announce) GeneratedMod.feedback(player, message, false);
    }

    /** 失去 guard 标签时的统一收回：技能全停、效果全摘；冷却保留（不算"重新转 CD"）。 */
    private static void deactivateAll(ServerPlayer player) {
        player.getTags().removeIf(tag -> tag.startsWith(GUARD_ACTIVE + ":"));
        PURSUIT_TICKS.remove(player.getUUID());
        WATCH_TICKS.remove(player.getUUID());
        if (LAST_TARGET_MASK.getOrDefault(player.getUUID(), 0) != 0) syncTargets(player);
        removeAmbient(player, MobEffects.STRENGTH);
        removeAmbient(player, MobEffects.SPEED);
        removeAmbient(player, MobEffects.RESISTANCE);
        removeAmbient(player, MobEffects.REGENERATION);
        removeAmbient(player, MobEffects.HEALTH_BOOST);
    }

    public static boolean canUse(Player player) {
        // 看守与沉默的约定：主动技能不看 Silenced，只看 guard 标签；
        // 沉默对被动的影响（暂停生命恢复 3）在 tick 里单独处理。
        // 旁观者模式一律不能用（与怪力同款 bug 修复：旁观者不该远程操控看守名单）。
        return player.getTags().contains(GUARD_TAG) && !player.isSpectator();
    }

    private static boolean hasActive(Player player, int ability) {
        return player.getTags().contains(GUARD_ACTIVE + ":" + ability);
    }

    // ---------------------------------------------------------------- 监管目标扫描

    /**
     * 能力四"监管"：把附近生存/冒险模式的玩家发给客户端，用感知能力一同一套紫色方块标记显示。
     * 与感知的差别：只盯玩家、半径定死、没有能量消耗——清单到就画，清单空就立刻消失。
     */
    private static void syncTargets(ServerPlayer player) {
        boolean watching = hasActive(player, 4);
        LAST_TARGET_MASK.put(player.getUUID(), watching ? 1 : 0);
        if (!watching || !(player.level() instanceof ServerLevel world)) {
            ServerPlayNetworking.send(player, new GuardTargetsPayload(new int[0], new double[0], new double[0], new double[0]));
            return;
        }
        double limit = WATCH_RANGE * WATCH_RANGE;
        int[] ids = new int[64];
        double[] xs = new double[64];
        double[] ys = new double[64];
        double[] zs = new double[64];
        int size = 0;
        for (ServerPlayer other : world.players()) {
            if (other == player || !other.isAlive()) continue;
            if (player.distanceToSqr(other) > limit) continue;
            // 与感知一致的豁免：创造/旁观模式的玩家不被监管锁定
            GameType gameMode = other.gameMode();
            if (gameMode != GameType.SURVIVAL && gameMode != GameType.ADVENTURE) continue;
            if (size >= ids.length) break;
            ids[size] = other.getId();
            xs[size] = other.getX();
            ys[size] = other.getY(0.55);
            zs[size] = other.getZ();
            size++;
        }
        ServerPlayNetworking.send(player, new GuardTargetsPayload(
            java.util.Arrays.copyOf(ids, size), java.util.Arrays.copyOf(xs, size),
            java.util.Arrays.copyOf(ys, size), java.util.Arrays.copyOf(zs, size)));
    }

    // ---------------------------------------------------------------- 效果维护

    /** 每 tick 保证"应该挂着的"效果都在；剩余不足 1 秒才续接，避免把倒计时永远重置。 */
    private static void applyEffect(Player player, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance existing = player.getEffect(effect);
        if (existing != null && existing.getAmplifier() == amplifier && existing.getDuration() > 20) return;
        // ambient=true 是"看守魔法那份"的指纹：玩家自己喝药水获得的效果不归魔法管
        player.addEffect(new MobEffectInstance(effect, 100, amplifier, true, false, true));
    }

    private static void removeAmbient(Player player, Holder<MobEffect> effect) {
        MobEffectInstance existing = player.getEffect(effect);
        // 完整指纹：本模组的效果是 ambient=true + 无粒子 + 图标；信标等原版来源是
        // ambient=true + 有粒子。只认完整指纹，避免摘技能时顺手删掉信标/潮涌效果。
        if (existing != null && existing.isAmbient() && !existing.isVisible()
            && existing.showIcon()) {
            player.removeEffect(effect);
        }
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

    /** 位掩码：bit N 为 1 = 能力 N 此刻正在运行（一、二可同时开；三、四是限时窗口）。 */
    private static int activeMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= ABILITY_COUNT; ability++) {
            if (hasActive(player, ability)) mask |= 1 << ability;
        }
        return mask;
    }

    private static int cooldownSeconds(Map<UUID, Integer> table, UUID uuid) {
        int ticks = table.getOrDefault(uuid, 0);
        return ticks <= 0 ? 0 : (int) Math.ceil(ticks / 20.0f);
    }

    /** 进行中倒计时（向上取整秒）：HUD 显示"还剩几秒"用。 */
    private static int remainingSeconds(Map<UUID, Integer> ticks, UUID uuid, int maxTicks) {
        int elapsed = ticks.getOrDefault(uuid, 0);
        int remaining = maxTicks - elapsed;
        return remaining <= 0 ? 0 : (int) Math.ceil(remaining / 20.0f);
    }

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 guard 标签；2 = 被沉默（看守被沉默只影响被动恢复，HUD 提示用）；3 = 旁观者
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(GUARD_TAG)) return 1;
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
        UUID uuid = player.getUUID();
        ServerPlayNetworking.send(player, new GuardStatePayload(
            canUse(player), blockReason(player), player.getTags().contains(SILENCED_TAG),
            selected(player), activeMask(player),
            cooldownSeconds(PURSUIT_COOLDOWNS, uuid), cooldownSeconds(WATCH_COOLDOWNS, uuid),
            remainingSeconds(PURSUIT_TICKS, uuid, PURSUIT_MAX_TICKS),
            remainingSeconds(WATCH_TICKS, uuid, WATCH_MAX_TICKS)));
    }

    private static String stateKey(Player player) {
        UUID uuid = player.getUUID();
        return canUse(player) + ":" + blockReason(player) + ":" + selected(player) + ":" + activeMask(player)
            + ":" + cooldownSeconds(PURSUIT_COOLDOWNS, uuid) + ":" + cooldownSeconds(WATCH_COOLDOWNS, uuid)
            + ":" + remainingSeconds(PURSUIT_TICKS, uuid, PURSUIT_MAX_TICKS)
            + ":" + remainingSeconds(WATCH_TICKS, uuid, WATCH_MAX_TICKS);
    }
}
