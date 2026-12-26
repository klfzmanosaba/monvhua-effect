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
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 漂浮魔法的能力四"寻空蜡翼"与能力五"回归大地"——纯表演层（抬的是观感，不是真方块）。
 *
 * 能力四（上升表演）：开启瞬间全场地震动（强烈段配"凋零风暴"级方块碎屑+烟尘柱），
 *   强烈段随机 5~15 秒后收敛为持续轻震；
 *   云层按用户要求"剧烈震动期间不下沉"，强震收尾转入轻震后才开始下坠——以约 16 格/秒
 *   穿过地表沉到施法者脚下 40 格（云从头顶掠过才有"升空"感，末地等无云维度自动跳过）；
 *   期间同维度所有
 *   没有 Floating 标签（且不是施法者本人）的玩家受到"向下的力"：重力 ×1.6、
 *   移动减速 15%——跳不高、落得快、走得沉。关闭即停（无落场震）。
 * 能力五（下降表演）：开启期间全场轻震，云层最多只抬回初始云层高度就停（若此前被能力四
 *   压下去过；本来就在默认高度则纹丝不动，不会越抬越远）；玩家受"不大于自然下落速度的
 *   向上的力"：
 *   缓降 + 跳跃增强——跳得更高、落得更慢、落地不掉血。关闭不是直接完事，而是进入
 *   "落场冲击"：随机 5~15 秒的强烈地震动后自行收敛归零。
 * 两者互斥：开着四按五 = 关掉四的效果、立刻切到五；反之亦然。落场冲击中
 *   按四/五也会先掐掉冲击再开新的一段。
 *
 * 限制：施法者需要 Floating 标签 + MonvhuaFull（创造视为拥有）、未被沉默；
 *   本能力不耗能、无冷却（能量只对能力一生效）。施法者死亡/下线/换维度/被沉默，
 *   表演当场静默收场。开关状态存命令标签（重启不丢），重启后自动接上"平缓段"。
 *
 * 实现要点：每个维度一份会话（后开的覆盖先开的）；震动强度曲线、方块碎屑粒子、
 *   音效全部在客户端 FloatQuakeState 本地推进，服务端只在相位切换时广播一条
 *   FloatQuakePayload。
 *
 * 力场一律走"额外加成"，不使用、也不碰药水效果——玩家自己喝的速度/跳跃/缓落药水
 *   照常生效、可叠加、也不会被本模组覆盖或移除：
 *   · 重力 ×1.6：GRAVITY 属性临时修饰符（崩溃/重启不残留）；
 *   · 减速：MOVEMENT_SPEED 属性修饰符 -15%，力度等于"缓慢 I"，独立于药水；
 *   · 跳跃：JUMP_STRENGTH 属性修饰符 +23.8%（0.42→0.52 初速），力度等于"跳跃提升 I"；
 *   · 缓降：不经药水，由 isSlowFallAffected 标记的玩家在"LivingEntity.getEffectiveGravity"
 *     里把下落重力钳到 0.01（与原版缓落同一数值），服务端每 tick 把其摔落距离清零
 *     免伤（原版缓落也是这么做的），并同步 FloatQuakeForcePayload 给本地玩家做客户端预测。
 *   属性修饰符自带客户端同步（jump_strength 是 tracked 属性），不需要额外补发。
 */
public final class FloatQuakeSystem {
    /** 会话相位。 */
    private static final int PHASE_ASCEND = 1;    // 能力四进行中（strongTicks 内强烈段，之后轻震）
    private static final int PHASE_DESCEND = 2;   // 能力五进行中（全程轻震）
    private static final int PHASE_LANDING = 3;   // 能力五关闭后的落场冲击（strongTicks 内强烈，之后归零收尾）

    /** 力场种类（ACTIVE_FORCES 位值）。 */
    private static final int FORCE_ASCEND = 1;    // 重力加深 + 移动减速
    private static final int FORCE_DESCEND = 2;   // 跳跃增强 + 缓降

    private static final String ASCEND_TAG = FloatSystem.FLOAT_ACTIVE + ":4";
    private static final String DESCEND_TAG = FloatSystem.FLOAT_ACTIVE + ":5";

    /** 强烈段随机长度：5~15 秒。 */
    private static final int STRONG_MIN = 100;
    private static final int STRONG_MAX = 300;
    /** 力场对账周期：中途改标签/换维度/进出的玩家，最迟 1 秒内补挂或摘除。 */
    private static final int FORCE_REFRESH_INTERVAL = 20;
    private static final double GRAVITY_BOOST = 0.6;          // 上升：重力 ×1.6
    private static final double SLOWNESS_FACTOR = -0.15;      // 上升：移动 -15%（缓慢 I 的力度）
    /** 下降：把跳跃初速从 0.42 抬到 0.52——与"跳跃提升 I"同高，但走属性不吃药水。 */
    private static final double JUMP_STRENGTH_FACTOR = 0.52 / 0.42 - 1.0;
    /**
     * 上升表演：云层沉到施法者脚下这么多格（穿过地表继续往下，造"我升起来了"的感觉，
     * 而不是停在头顶）。下降表演（能力五"回归大地"）按用户要求最多只把云抬回
     * 维度初始云层高度，不会越抬越远。
     */
    private static final double CLOUD_SINK_BELOW = 40.0;

    private static final ResourceLocation GRAVITY_MODIFIER = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "quake_gravity");
    private static final ResourceLocation SLOWNESS_MODIFIER = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "quake_slowness");
    private static final ResourceLocation JUMP_MODIFIER = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "quake_jump");

    private static final class Session {
        UUID caster;
        int phase;
        int strongTicks;
        double cloudTargetY;
    }

    private static final Map<ResourceKey<Level>, Session> SESSIONS = new HashMap<>();
    /** uuid → 已挂力场（FORCE_*）；只覆盖在线玩家，掉线即清。 */
    private static final Map<UUID, Integer> ACTIVE_FORCES = new HashMap<>();
    /** 已把"缓降力场"标记同步为 true 的玩家；下次对账若不再受力会补发 false。 */
    private static final Set<UUID> SLOW_FALL_SENT = new HashSet<>();
    private static int forceCounter;

    private FloatQuakeSystem() {
    }

    // ---------------------------------------------------------------- 开关入口

    /** 魔法键按下（ability = 4 或 5）。所有前置校验都在 FloatSystem.toggle 里做完才轮到这。 */
    public static void toggle(ServerPlayer player, int ability) {
        ServerLevel world = player.level();
        MinecraftServer server = player.getServer();
        ResourceKey<Level> key = world.dimension();
        Session s = SESSIONS.get(key);
        boolean mine = s != null && player.getUUID().equals(s.caster);

        if (ability == 4) {
            if (mine && s.phase == PHASE_ASCEND) {
                // 按用户要求：能力四/五的开关不再发任何"已启用/已停止"文字描述，表演本身就是反馈
                stopTagsOf(player);
                endSession(server, key, world);
                FloatSystem.syncNow(player);
                return;
            }
            stopTagsOf(player);
            if (!mine && s != null) stopTagsOf(getCaster(server, s));
            startAscend(player, key, world);
            FloatSystem.syncNow(player);
            return;
        }

        // ability == 5
        if (mine && s.phase == PHASE_DESCEND) {
            // 关闭下降 = 落场：进入随机 5~15 秒的强烈冲击段
            stopTagsOf(player);
            player.addTag(DESCEND_TAG); // 保留开关语义：落场期间仍算"这段表演的收尾"
            s.phase = PHASE_LANDING;
            s.strongTicks = STRONG_MIN + world.random.nextInt(STRONG_MAX - STRONG_MIN + 1);
            s.cloudTargetY = naturalCloudY(world);
            refreshForces(server);
            broadcast(world, 3, s.strongTicks / 20.0F, s.cloudTargetY);
            FloatSystem.syncNow(player);
            return;
        }
        if (mine && s.phase == PHASE_LANDING) {
            stopTagsOf(player);
            endSession(server, key, world);
            FloatSystem.syncNow(player);
            return;
        }
        stopTagsOf(player);
        if (!mine && s != null) stopTagsOf(getCaster(server, s));
        startDescend(player, key, world);
        FloatSystem.syncNow(player);
    }

    private static void startAscend(ServerPlayer player, ResourceKey<Level> key, ServerLevel world) {
        Session s = new Session();
        s.caster = player.getUUID();
        s.phase = PHASE_ASCEND;
        s.strongTicks = STRONG_MIN + world.random.nextInt(STRONG_MAX - STRONG_MIN + 1);
        double natural = naturalCloudY(world);
        s.cloudTargetY = Double.isNaN(natural) ? Double.NaN : Mth.clamp(
            Math.min(natural, player.getEyeY() - CLOUD_SINK_BELOW),
            world.getMinY() + 8, world.getMaxY());
        SESSIONS.put(key, s);
        player.addTag(ASCEND_TAG);
        broadcast(world, 2, s.strongTicks / 20.0F, s.cloudTargetY);
        refreshForces(player.getServer());
    }

    private static void startDescend(ServerPlayer player, ResourceKey<Level> key, ServerLevel world) {
        Session s = new Session();
        s.caster = player.getUUID();
        s.phase = PHASE_DESCEND;
        s.strongTicks = 0;
        // 按用户要求：能力五"回归大地"最多把云抬回初始云层高度就停，不会越抬越远
        s.cloudTargetY = naturalCloudY(world);
        SESSIONS.put(key, s);
        player.addTag(DESCEND_TAG);
        broadcast(world, 1, 0.0F, s.cloudTargetY);
        refreshForces(player.getServer());
    }

    private static void endSession(MinecraftServer server, ResourceKey<Level> key, ServerLevel world) {
        if (SESSIONS.remove(key) != null) {
            refreshForces(server);
            broadcast(world, 0, 0.0F, naturalCloudY(world));
        }
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<ResourceKey<Level>, Session>> it = SESSIONS.entrySet().iterator();
        boolean dropped = false;
        while (it.hasNext()) {
            Map.Entry<ResourceKey<Level>, Session> entry = it.next();
            ServerLevel world = server.getLevel(entry.getKey());
            if (world == null) {
                it.remove();
                dropped = true;
                continue;
            }
            ServerPlayer caster = getCaster(server, entry.getValue());
            if (caster == null || !caster.isAlive() || !caster.level()
                .dimension().equals(entry.getKey())) {
                // 施法者掉线/死亡/去了别的维度：表演就地收场
                if (caster != null) stopTagsOf(caster);
                broadcast(world, 0, 0.0F, naturalCloudY(world));
                it.remove();
                dropped = true;
                continue;
            }
            if (caster.getTags().contains(FloatSystem.SILENCED_TAG)
                || !caster.getTags().contains(FloatSystem.FLOAT_TAG)
                || caster.isSpectator()) {
                // 被沉默、丢了 Floating 标签、或切了旁观（本 bug 修复）：表演静默收场，不打扰任何人
                stopTagsOf(caster);
                broadcast(world, 0, 0.0F, naturalCloudY(world));
                it.remove();
                dropped = true;
                continue;
            }
            Session s = entry.getValue();
            boolean ended = false;
            if (s.strongTicks > 0 && (s.phase == PHASE_ASCEND || s.phase == PHASE_LANDING)) {
                s.strongTicks--;
                if (s.strongTicks == 0) {
                    if (s.phase == PHASE_ASCEND) {
                        // 强烈段结束 → 持续轻震（能力一直开着）
                        broadcast(world, 1, 0.0F, s.cloudTargetY);
                    } else {
                        // 落场冲击结束 → 整体收场
                        stopTagsOf(caster);
                        broadcast(world, 0, 0.0F, naturalCloudY(world));
                        it.remove();
                        dropped = true;
                        ended = true;
                    }
                }
            }
            if (ended) continue;
            // 重启后标签还在、会话却是新接管的：能力开关被玩家关掉但没人广播 → 这里补摘
            if (!hasOwnTag(caster, s.phase)) {
                broadcast(world, 0, 0.0F, naturalCloudY(world));
                it.remove();
                dropped = true;
                continue;
            }
            if (s.phase == PHASE_DESCEND) {
                // 缓降落地的"免摔"：像原版缓落一样每 tick 抹平摔落距离（免伤在结算前生效）
                for (ServerPlayer p : world.players()) {
                    if (!exempt(p, s)) p.fallDistance = 0.0;
                }
            }
        }

        // 重启续演：标签还在、会话却没了（开服重建）→ 直接以"平缓段"接管，不重放强烈震
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive()) continue;
            boolean ascend = player.getTags().contains(ASCEND_TAG);
            boolean descend = player.getTags().contains(DESCEND_TAG);
            if (!ascend && !descend) continue;
            ServerLevel world = player.level();
            ResourceKey<Level> key = world.dimension();
            if (SESSIONS.containsKey(key)) continue;
            if (player.getTags().contains(FloatSystem.SILENCED_TAG)
                || !player.getTags().contains(FloatSystem.FLOAT_TAG)
                || player.isSpectator()) {
                // 旁观者不续演（本 bug 修复）：切旁观当帧就地收场，只清标签不广播
                stopTagsOf(player);
                continue;
            }
            Session s = new Session();
            s.caster = player.getUUID();
            s.phase = ascend ? PHASE_ASCEND : PHASE_DESCEND;
            s.strongTicks = 0;
            double natural = naturalCloudY(world);
            s.cloudTargetY = Double.isNaN(natural) ? Double.NaN
                : ascend ? Mth.clamp(Math.min(natural, player.getEyeY() - CLOUD_SINK_BELOW),
                    world.getMinY() + 8, world.getMaxY())
                : natural;   // 能力五：最多抬回初始云高
            SESSIONS.put(key, s);
            broadcast(world, 1, 0.0F, s.cloudTargetY);
            dropped = true;
        }

        // 力场对账：会话增删当帧对账一次；平时每 FORCE_REFRESH_INTERVAL tick 对账一次，
        // 兜住"中途拿到/丢了 Floating 标签""换维度""中途进服"这类情况。
        if (dropped) {
            forceCounter = 0;
            refreshForces(server);
        } else if (!SESSIONS.isEmpty() && ++forceCounter >= FORCE_REFRESH_INTERVAL) {
            forceCounter = 0;
            refreshForces(server);
        }
    }

    // ---------------------------------------------------------------- 力场

    /** 全量对账：该受力的挂上、不该受力的摘掉、换了力的换档，并把缓降标记同步给客户端。 */
    private static void refreshForces(MinecraftServer server) {
        Set<UUID> present = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            present.add(uuid);
            int want = desiredForce(player);
            int have = ACTIVE_FORCES.getOrDefault(uuid, 0);
            if (want == 0 && have == 0) continue;
            if (want != have) {
                clearForces(player);
                ACTIVE_FORCES.put(uuid, want);
            }
            if (want == FORCE_ASCEND) {
                addMultiplier(player, Attributes.MOVEMENT_SPEED, SLOWNESS_MODIFIER, SLOWNESS_FACTOR);
                addMultiplier(player, Attributes.GRAVITY, GRAVITY_MODIFIER, GRAVITY_BOOST);
            } else if (want == FORCE_DESCEND) {
                addMultiplier(player, Attributes.JUMP_STRENGTH, JUMP_MODIFIER, JUMP_STRENGTH_FACTOR);
                syncSlowFall(player, true);
            }
        }
        // 掉线玩家的记录清掉（临时修饰符本就随实例消失，缓降标记由客户端离场自清）
        ACTIVE_FORCES.keySet().retainAll(present);
        SLOW_FALL_SENT.retainAll(present);
    }

    /** 此刻该玩家该吃哪种力场（0 = 不吃）。以他"当前所在维度"的会话为准。 */
    private static int desiredForce(ServerPlayer player) {
        Session s = SESSIONS.get(player.level().dimension());
        if (s == null || exempt(player, s)) return 0;
        return switch (s.phase) {
            case PHASE_ASCEND -> FORCE_ASCEND;
            case PHASE_DESCEND -> FORCE_DESCEND;
            default -> 0;
        };
    }

    /** 缓降力场是否正作用在这个实体上（服务端 mixin 查询用）。 */
    public static boolean isSlowFallAffected(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        return ACTIVE_FORCES.getOrDefault(player.getUUID(), 0) == FORCE_DESCEND;
    }

    private static void clearForces(ServerPlayer player) {
        removeMultiplier(player, Attributes.MOVEMENT_SPEED, SLOWNESS_MODIFIER);
        removeMultiplier(player, Attributes.JUMP_STRENGTH, JUMP_MODIFIER);
        removeMultiplier(player, Attributes.GRAVITY, GRAVITY_MODIFIER);
        syncSlowFall(player, false);
    }

    /** 把"你在缓降力场里"同步给客户端（本地玩家靠它做预测，别人看他靠服务端速度包）。 */
    private static void syncSlowFall(ServerPlayer player, boolean on) {
        UUID uuid = player.getUUID();
        if (on) {
            if (SLOW_FALL_SENT.add(uuid)) ServerPlayNetworking.send(player, new FloatQuakeForcePayload(true));
        } else if (SLOW_FALL_SENT.remove(uuid)) {
            ServerPlayNetworking.send(player, new FloatQuakeForcePayload(false));
        }
    }

    /** 没有 Floating 标签、也不是施法者本人的玩家才会被"力的表演"作用。 */
    private static boolean exempt(ServerPlayer player, Session s) {
        return player.getUUID().equals(s.caster)
            || player.getTags().contains(FloatSystem.FLOAT_TAG);
    }

    private static void addMultiplier(ServerPlayer player,
                                      net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                      ResourceLocation id, double value) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null || instance.getModifier(id) != null) return;
        instance.addTransientModifier(new AttributeModifier(id, value,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void removeMultiplier(ServerPlayer player,
                                         net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                         ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.getModifier(id) != null) instance.removeModifier(id);
    }

    // ---------------------------------------------------------------- 广播与状态查询

    private static void broadcast(ServerLevel world, int shakeMode, float strongSeconds, double cloudTargetY) {
        FloatQuakePayload payload = new FloatQuakePayload(shakeMode, strongSeconds, cloudTargetY);
        for (ServerPlayer player : world.players()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    /** 新玩家进服：把当前表演补发给他（云层高度按会话记录的目标续播；力场当帧对账）。 */
    public static void onJoin(ServerPlayer player) {
        Session s = SESSIONS.get(player.level().dimension());
        if (s != null) {
            int mode = switch (s.phase) {
                case PHASE_ASCEND -> s.strongTicks > 0 ? 2 : 1;
                case PHASE_DESCEND -> 1;
                default -> s.strongTicks > 0 ? 3 : 0;
            };
            if (mode != 0) {
                ServerPlayNetworking.send(player,
                    new FloatQuakePayload(mode, s.strongTicks / 20.0F, s.cloudTargetY));
            }
        }
        refreshForces(player.getServer());
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ACTIVE_FORCES.remove(uuid);
        SLOW_FALL_SENT.remove(uuid);
        for (Map.Entry<ResourceKey<Level>, Session> entry : new java.util.ArrayList<>(SESSIONS.entrySet())) {
            if (!entry.getValue().caster.equals(uuid)) continue;
            ServerLevel world = player.getServer().getLevel(entry.getKey());
            if (world != null) broadcast(world, 0, 0.0F, naturalCloudY(world));
            SESSIONS.remove(entry.getKey());
            refreshForces(player.getServer());
        }
    }

    public static void resetTransient() {
        SESSIONS.clear();
        ACTIVE_FORCES.clear();
        SLOW_FALL_SENT.clear();
        forceCounter = 0;
    }

    /** 施法者自己的视角：能力四/五是否在开着（HUD 与轮盘要显示状态）。 */
    public static boolean isAscend(ServerPlayer player) {
        Session s = SESSIONS.get(player.level().dimension());
        return s != null && s.phase == PHASE_ASCEND && player.getUUID().equals(s.caster);
    }

    public static boolean isDescend(ServerPlayer player) {
        Session s = SESSIONS.get(player.level().dimension());
        return s != null && (s.phase == PHASE_DESCEND || s.phase == PHASE_LANDING)
            && player.getUUID().equals(s.caster);
    }

    private static boolean hasOwnTag(ServerPlayer caster, int phase) {
        return caster.getTags().contains(phase == PHASE_ASCEND ? ASCEND_TAG : DESCEND_TAG);
    }

    private static ServerPlayer getCaster(MinecraftServer server, Session s) {
        return s == null ? null : server.getPlayerList().getPlayer(s.caster);
    }

    private static void stopTagsOf(ServerPlayer player) {
        if (player == null) return;
        player.getTags().remove(ASCEND_TAG);
        player.getTags().remove(DESCEND_TAG);
    }

    /** 本维度默认云层高度；没有云层的维度（末地）返回 NaN，客户端会跳过云层动画。 */
    private static double naturalCloudY(ServerLevel world) {
        return world.dimensionType().cloudHeight().map(Integer::doubleValue).orElse(Double.NaN);
    }
}
