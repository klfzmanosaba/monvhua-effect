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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "漂浮"魔法（需 Floating 标签）的服务端实现。原版附魔书外观，一条能量槽（上限 1000）。
 *
 * 能力一"漂浮"：无 CD，魔法键开关；开着获得创造同款飞行（启动瞬间原地悬空，
 *   之后按原版规则用空格起降）。只有"真的在飞"才抽能量：开着技能但没飞
 *   （落地走人、站着不动）一分不掉，也不算使用魔法。
 *   开着时若坐在载具上（矿车/马/骆驼/船），空格改为把"载具"顶起来上升、
 *   松手载具约 2.8 格/秒缓降（不占 shift 下车键），载具上的乘客一并带飞——
 *   数值见 FloatMount，客户端侧 FloatMountClient，矿车侧 MinecartFloatMixin。
 * 能力二、三：尚未构思，轮盘里锁定占位。
 * 能力四"寻空蜡翼" / 能力五"回归大地"：需 MonvhuaFull（创造视为拥有）的
 *   "升空/降场"表演开关，实现见 FloatQuakeSystem（本类只做校验与路由）。
 * 被动"缓降"：带 Floating 标签且未被沉默时持续把摔落距离清零，配合 EntityFloatFallMixin
 *   取消原版摔落伤害——连"只按掉落距离判定"的骨折类模组也抓不到证据。
 * 被沉默时：主动能力当场解除且无法启动，缓降被动同样失效（摔落距离照常累计，
 *   骨折类模组也能正常判）；但摔落伤害由 LivingEntityFloatFallCapMixin 封顶
 *   {@link #SILENCED_FALL_DAMAGE} 点（4 颗心）——防止人误飞进禁行方块上空被收掉
 *   飞行后直接摔死。沉默全程静默处理，不发任何提示。
 *
 * 能量：关闭技能时每秒回复 100；开着技能只按"飞行 tick"扣对应档位的量，
 *   不飞不扣也不回。被抽干即锁定（float_depleted 标签），必须回满 1000 才能
 *   再次使用。消耗与飞行速度按 monvhua 分数分 7 档
 *   （0/10/25/45/60/70/80 → 每飞行秒 100/80/60/40/20/10/5，垂直速度 0.1~1.0 倍创造）；
 *   MonvhuaFull（创造视为拥有）飞行不耗能量、垂直速度 1.2 倍创造。
 *   档位倍率只作用于垂直升降（见 ClientPlayerFloatVerticalMixin），
 *   水平飞行速度永远是创造基准值，不受本魔法影响。
 *
 * 开关状态存命令标签（脱手持续、重登不丢），能量存记分板（重启不白给）。
 */
public final class FloatSystem {
    public static final String FLOAT_TAG = "Floating";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    public static final String FULL_TAG = "MonvhuaFull";
    /** 能量抽干后的锁定标记（写进玩家数据，重启服务器也不会被绕过）。 */
    public static final String DEPLETED_TAG = GeneratedMod.MOD_ID + ".float_depleted";
    public static final String FLOAT_ACTIVE = GeneratedMod.MOD_ID + ".float_active";
    /** 唯一能力的开关标签（漂浮只有一个主动能力，不需要能力编号后缀）。 */
    private static final String ACTIVE_TAG = FLOAT_ACTIVE + ":1";
    /** 能量槽存档：掉线/重启不会白给一管新能量。 */
    public static final String ENERGY_OBJECTIVE = "hiromagic_fe";

    public static final int ENERGY_MAX = 1000;
    /** 被沉默时摔落伤害的上限：8 点 = 4 颗心（computeFallDamage 返回的就是扣血点数）。 */
    public static final int SILENCED_FALL_DAMAGE = 8;
    /** 能量收支按"每秒"结算，正好对上用户给的每秒回复/每秒消耗数值。 */
    private static final int ENERGY_INTERVAL = 20;
    /** 不使用魔法时的固定回复速度（本魔法回复速度不吃分数档位）。 */
    private static final int REGEN_PER_SECOND = 100;
    /** 创造模式的飞行速度基准（原版 PlayerAbilities 默认值）：服务端恒用它，档位倍率只加在垂直方向。 */
    private static final float CREATIVE_FLY_SPEED = 0.05F;

    /** 档位：索引 0..6 对应分数 0/10/25/45/60/70/80。只作用于垂直升降，水平速度不动。 */
    private static final int[] COST = {100, 80, 60, 40, 20, 10, 5};
    private static final double[] SPEED_MULT = {0.1, 0.1, 0.2, 0.4, 0.6, 0.8, 1.0};

    private static final Map<UUID, Integer> ENERGY = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    /** 轮盘当前选中档位（1..5）：释放魔法键按它分流到对应能力。 */
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    /** 飞行权限"发放名册"：只收回我们自己给出去的，别人（/ability、其他模组）给的不动。 */
    private static final Set<UUID> FLIGHT_GRANTED = new HashSet<>();
    /** 本秒内"真的在飞"的 tick 数：能量只按飞行时长扣，落地/悬停待机不计费。 */
    private static final Map<UUID, Integer> FLIGHT_TICKS = new HashMap<>();
    private static int tickCounter;

    private FloatSystem() {
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        tickCounter++;
        boolean settle = tickCounter % ENERGY_INTERVAL == 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            if (!player.getTags().contains(FLOAT_TAG)) {
                // 没有标签：能力当场关闭、飞行收回（能量缓存留着，重新拿到标签不会白给一管新的）
                FLIGHT_TICKS.remove(uuid);
                if (isActive(player)) stopAll(player, "漂浮魔法已失效", true);
                applyFlight(player);
                syncIfChanged(player);
                continue;
            }
            // 被动"缓降"第一道保险（未沉默时）：任何时候都别让人从你身上读到"掉落距离"。
            // 摔落伤害由 EntityFloatFallMixin 在结算点整体拦下，这里负责把数值抹平，
            // 免得"没摔伤但按距离骨折"的模组抓到残留的旧数字。
            // 沉默时被动失效：摔落距离照常累计，伤害改由 LivingEntityFloatFallCapMixin 封顶 4 颗心。
            // 旁观者按沉默同一套走（本 bug 修复）：开关静默解除、旁观飞行绝不误计费。
            boolean silenced = player.getTags().contains(SILENCED_TAG) || player.isSpectator();
            if (!silenced && player.fallDistance != 0.0) player.fallDistance = 0.0;
            if (silenced && isActive(player)) {
                // 沉默不打扰人：当场静默解除，不弹任何提示
                stopAll(player, null, false);
            }
            // 计费口径：技能开着、没被沉默、没耗尽，且这一刻真的处于飞行状态
            if (!silenced && isActive(player) && !isDepleted(player) && player.isAlive()) {
                // 骑乘漂浮并入飞行计费口径：按住空格、载具真在往上爬的 tick 才记；
                // 松手滑降不扣（矿车以外的载具位置由客户端权威回传，服务端测不准离地）
                boolean mountFloat = isMountFloatActive(player) && player.getLastClientInput().jump();
                if (player.getAbilities().flying || mountFloat) {
                    FLIGHT_TICKS.merge(uuid, 1, Integer::sum);
                }
            }
            if (settle) settleEnergy(player);
            applyFlight(player);
            syncIfChanged(player);
        }
    }

    public static void onJoin(ServerPlayer player) {
        ENERGY.put(player.getUUID(), loadEnergy(player));
        SELECTED.putIfAbsent(player.getUUID(), 1);
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ENERGY.remove(uuid);
        LAST_SYNCED.remove(uuid);
        SELECTED.remove(uuid);
        FLIGHT_GRANTED.remove(uuid);
        FLIGHT_TICKS.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态；开关在命令标签、能量在记分板，都随存档走。 */
    public static void resetTransient() {
        ENERGY.clear();
        LAST_SYNCED.clear();
        SELECTED.clear();
        FLIGHT_GRANTED.clear();
        FLIGHT_TICKS.clear();
        tickCounter = 0;
    }

    // ---------------------------------------------------------------- 开关与选择

    /** 释放魔法按下沿开/关对应能力（客户端只在手持漂浮魔法书时才发这个包）。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.FLOAT_ITEM)) return;
        if (ability < 1 || ability > 5) return;
        if (ability == 2 || ability == 3) {
            GeneratedMod.feedback(player, "能力二、能力三尚未构思，敬请期待", false);
            return;
        }
        if (!player.getTags().contains(FLOAT_TAG)) {
            GeneratedMod.feedback(player, "漂浮魔法需要 Floating 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            // 沉默期间开不了新能力，也打断旧的——全程静默，不弹提示
            if (isActive(player)) stopAll(player, null, false);
            else sync(player);
            return;
        }
        if (ability == 4 || ability == 5) {
            // 寻空蜡翼 / 回归大地：仅限 MonvhuaFull（创造视为拥有）；不耗能、无 CD，
            // 表演会话与全场力场的具体逻辑见 FloatQuakeSystem。
            if (!hasFull(player)) {
                GeneratedMod.feedback(player, ability == 4
                    ? "能力四「寻空蜡翼」需要 MonvhuaFull 标签"
                    : "能力五「回归大地」需要 MonvhuaFull 标签", false);
                return;
            }
            FloatQuakeSystem.toggle(player, ability);
            return;
        }
        if (isActive(player)) {
            player.getTags().remove(ACTIVE_TAG);
            GeneratedMod.feedback(player, "已关闭：漂浮", false);
            applyFlight(player);
            sync(player);
            return;
        }
        if (isDepleted(player)) {
            GeneratedMod.feedback(player, "漂浮能量已耗尽，回满之前无法使用（" + energy(player) + "/"
                + ENERGY_MAX + "）", false);
            return;
        }
        player.addTag(ACTIVE_TAG);
        // 按用户要求：只留一句开关确认，括号里的耗能量/飞行速度说明撤掉
        GeneratedMod.feedback(player, "已启用：漂浮", true);
        applyFlight(player);
        // 启动瞬间直接进入悬停：和创造双击空格同一状态机，之后的起降按原版操作走。
        Abilities abilities = player.getAbilities();
        if (!abilities.flying && !isVanillaFlyMode(player)) {
            abilities.flying = true;
            player.onUpdateAbilities();
        }
        sync(player);
    }

    /** 轮盘选中：记下档位（魔法键按它分流），回发一次状态兜底。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability >= 1 && ability <= 5) SELECTED.put(player.getUUID(), ability);
        sync(player);
    }

    /** 整体关闭（掉标签/沉默/抽干共用）：摘开关标签、当场收回飞行。 */
    private static void stopAll(ServerPlayer player, String message, boolean announce) {
        boolean any = isActive(player);
        player.getTags().remove(ACTIVE_TAG);
        if (any) {
            applyFlight(player);
            if (announce) GeneratedMod.feedback(player, message, false);
        }
        sync(player);
    }

    public static boolean canUse(Player player) {
        // 旁观者模式一律不能用（与怪力同款 bug 修复）
        return player.getTags().contains(FLOAT_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    private static boolean isActive(Player player) {
        return player.getTags().contains(ACTIVE_TAG);
    }

    // ---------------------------------------------------------------- 骑乘漂浮（能力一的载具版）

    /**
     * 骑乘漂浮模式判定：能力开着（同飞行前提）、没被沉默、没耗尽，且这个玩家
     * 正"掌控"着一个可驾驶载具（矿车/马骆驼船，判定表见 FloatMount.isSteerable）。
     * 只管驾驶位——骆驼上坐两个人，说了算的是驾驶员，乘客照样被一并带飞
     * （乘客位置由原版 updatePassengerPosition 跟着载具走，不需要代码）。
     *
     * 物理分工（为什么这里只有判定）：
     *   马、骆驼、船：位移在客户端权威（原版如此），客户端 FloatMountClient
     *     每 tick 改写载具垂直速度；服务端这边本来就不积分骑乘中载具的位置，
     *     收到的 VehicleMoveC2SPacket 直接照单全收，飞行轨迹自然同步给其他人。
     *   矿车：位移在服务端权威，接管整个在 MinecartFloatMixin 里做。
     */
    public static boolean isMountFloatActive(ServerPlayer player) {
        if (!isActive(player) || isDepleted(player) || !player.isAlive()
            || player.getTags().contains(SILENCED_TAG)) return false;
        net.minecraft.world.entity.Entity vehicle = player.getControlledVehicle();
        return vehicle != null && vehicle.getControllingPassenger() == player
            && FloatMount.isSteerable(vehicle);
    }

    /** 骑乘漂浮用哪个速度档：与飞行垂直速度同一套分数档位（矿车在服务端接管时用）。 */
    public static int mountSpeedPercent(ServerPlayer player) {
        return speedPercent(player);
    }

    // ---------------------------------------------------------------- 飞行状态

    /**
     * 每 tick 对一次"飞行账"（只认 FLIGHT_GRANTED 名册，不碰别人发放的飞行权限）：
     * 名册里没有、能力却开着 → 补发（覆盖重启后名册清空、创造切回生存等场景）；
     * 名册里有、能力却关了 → 收回并恢复默认速度。
     * flySpeed 恒为创造基准值——档位倍率只加在垂直升降上（客户端
     * ClientPlayerFloatVerticalMixin 负责），水平飞行速度不受本魔法影响。
     * 创造与旁观完全不管——它们自带飞行，硬改反而会把人钉在半空落不了地。
     */
    private static void applyFlight(ServerPlayer player) {
        if (isVanillaFlyMode(player)) return;
        UUID uuid = player.getUUID();
        boolean granted = FLIGHT_GRANTED.contains(uuid);
        boolean want = isActive(player) && !isDepleted(player)
            && !player.getTags().contains(SILENCED_TAG) && player.isAlive();
        if (!want && !granted) return; // 我们既没给过、也不该给：别人的权限原样不动
        Abilities abilities = player.getAbilities();
        if (want) {
            if (!granted || !abilities.mayfly || abilities.getFlyingSpeed() != CREATIVE_FLY_SPEED) {
                abilities.mayfly = true;
                abilities.setFlyingSpeed(CREATIVE_FLY_SPEED);
                player.onUpdateAbilities();
            }
            FLIGHT_GRANTED.add(uuid);
        } else {
            // 灭世魔女被动"创造飞行"还指着这趟飞行：只摘我们的名册、不收回权限，
            // 免得关漂浮时把人家的被动一脚踢掉（反向避让见 ApocalypseSystem.applyFlight）。
            if (ApocalypseSystem.passiveFlightWants(player)) {
                FLIGHT_GRANTED.remove(uuid);
                return;
            }
            abilities.mayfly = false;
            abilities.setFlyingSpeed(CREATIVE_FLY_SPEED);
            if (abilities.flying) abilities.flying = false;
            player.onUpdateAbilities();
            FLIGHT_GRANTED.remove(uuid);
        }
    }

    /**
     * 漂浮能力此刻是否还想占着飞行权限（与 applyFlight 的 want 同一口径）。
     * ApocalypseSystem 收回被动飞行前读它，做反向避让。
     */
    public static boolean wantsFlightGrant(ServerPlayer player) {
        return !isVanillaFlyMode(player)
            && isActive(player) && !isDepleted(player)
            && !player.getTags().contains(SILENCED_TAG) && player.isAlive();
    }

    /** 创造/旁观：原版自己管飞行权限，我们一个字都不改。 */
    private static boolean isVanillaFlyMode(ServerPlayer player) {
        GameType mode = player.gameMode();
        return mode == GameType.CREATIVE || mode == GameType.SPECTATOR;
    }

    // ---------------------------------------------------------------- 分数档位

    /** 创造模式按满分（80+）处理，方便单人测试整套漂浮。 */
    private static int score(Player player) {
        return player.getAbilities().instabuild ? 100 : GeneratedMod.score(player, "monvhua");
    }

    private static int tier(Player player) {
        int score = score(player);
        if (score >= 80) return 6;
        if (score >= 70) return 5;
        if (score >= 60) return 4;
        if (score >= 45) return 3;
        if (score >= 25) return 2;
        if (score >= 10) return 1;
        return 0;
    }

    /** 创造模式视为拥有 MonvhuaFull：不耗能量、满速 1.2 倍（与其他魔法同一惯例）。能力四/五的门槛也用它。 */
    public static boolean hasFull(Player player) {
        return player.getAbilities().instabuild || player.getTags().contains(FULL_TAG);
    }

    /** 本档每秒消耗。MonvhuaFull（或创造）时为 0（不消耗能量）。 */
    private static int costPerSecond(Player player) {
        return hasFull(player) ? 0 : COST[tier(player)];
    }

    /** 本档垂直飞行速度（对创造速度的百分比，界面显示与客户端垂直倍率都读这个）。 */
    private static int speedPercent(Player player) {
        return hasFull(player) ? 120 : (int) Math.round(SPEED_MULT[tier(player)] * 100);
    }

    // ---------------------------------------------------------------- 能量

    private static int energy(Player player) {
        Integer cached = ENERGY.get(player.getUUID());
        if (cached != null) return cached;
        // 中途才拿到 Floating 标签（/tag 命令、别的模组给的）：直接读存档，不给白送的满能量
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

    /**
     * 每秒结算一次：关闭才回复；开着按"这一秒里真正在飞的 tick 数"折算扣能，
     * 一秒都没飞就一分不扣（也不回复）。抽干即锁定，回满才解锁。
     */
    private static void settleEnergy(ServerPlayer player) {
        int value = energy(player);
        Integer recorded = FLIGHT_TICKS.remove(player.getUUID());
        int flightTicks = recorded == null ? 0 : Math.min(ENERGY_INTERVAL, recorded);

        if (hasFull(player)) {
            // 满标签：不消耗能量，顺带把槽位保持在全满，界面不会显示一半
            value = ENERGY_MAX;
            player.getTags().remove(DEPLETED_TAG);
        } else if (isActive(player)) {
            // 只按飞行时长计费：飞行 tick 占本秒的比例 × 本档每秒消耗
            int cost = (int) Math.round(COST[tier(player)] * (flightTicks / (double) ENERGY_INTERVAL));
            value = Mth.clamp(value - cost, 0, ENERGY_MAX);
        } else {
            value = Math.min(ENERGY_MAX, value + REGEN_PER_SECOND);
        }

        ENERGY.put(player.getUUID(), value);
        GeneratedMod.setScore(player, ENERGY_OBJECTIVE, value);

        if (value == 0 && !hasFull(player) && !isDepleted(player)) {
            player.addTag(DEPLETED_TAG);
            stopAll(player, "漂浮能量耗尽，回满之前无法使用", true);
        } else if (!hasFull(player) && value >= ENERGY_MAX && isDepleted(player)) {
            player.getTags().remove(DEPLETED_TAG);
            GeneratedMod.feedback(player, "漂浮能量已回满，可以重新使用能力", true);
        }
    }

    // ---------------------------------------------------------------- 同步

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 Floating 标签；2 = 被沉默；3 = 旁观者（与客户端 GeneratedModClient.REASON_* 对应）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(FLOAT_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    /** 强制回发一次状态（能力四/五开关、落场等关键节点用；平时由 tick 里的 diff 同步兜底）。 */
    public static void syncNow(ServerPlayer player) {
        sync(player);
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
        ServerPlayNetworking.send(player, new FloatStatePayload(
            canUse(player), blockReason(player), isActive(player),
            energy(player), ENERGY_MAX, isDepleted(player),
            costPerSecond(player), speedPercent(player), REGEN_PER_SECOND,
            hasFull(player), selected(player),
            FloatQuakeSystem.isAscend(player), FloatQuakeSystem.isDescend(player)));
    }

    /** 选中档位：没记录过按 1 算。 */
    private static int selected(Player player) {
        Integer value = SELECTED.get(player.getUUID());
        return value == null || value < 1 || value > 5 ? 1 : value;
    }

    private static String stateKey(ServerPlayer player) {
        return canUse(player) + ":" + blockReason(player) + ":" + isActive(player)
            + ":" + energy(player) + ":" + isDepleted(player) + ":" + costPerSecond(player)
            + ":" + speedPercent(player) + ":" + hasFull(player) + ":" + player.isAlive()
            + ":" + selected(player) + ":" + FloatQuakeSystem.isAscend(player)
            + ":" + FloatQuakeSystem.isDescend(player);
    }
}
