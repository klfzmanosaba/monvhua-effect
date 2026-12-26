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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * "幻视"魔法（Vision 标签）的服务端实现：脚印追踪，全程不生成任何实体。
 *
 * 性能架构（按用户给的原理落地）：
 * 1) 降采样记录：玩家只在"带 player 标签 + 踩在地面（isOnGround）+ 离上一个脚印超过 2 格"
 *    时留一个脚印；
 *    每个脚印只存 x/y/z（float）、留下它的玩家名与其 UUID（寻迹二技能要回答"谁、多久之前"，
 *    UUID 用于施法时跳过自己的脚印），其余一概不存。
 * 2) 空间分组：脚印按"区块坐标"分组存进 Map<Long, List<Footprint>>，扫描只看周围的区块，
 *    48 分钟攒出十万脚印也只摊薄在几百个区块里。
 * 3) 时间分桶：48 个队列对应 48 分钟，每分钟翻一个槽——把最老那一桶整体从空间表里摘掉，
 *    清理开销均摊到每一分钟，任何一 tick 都没有全表遍历。
 * 4) 表现层：扫描结果打包成一个 S2C 自定义包、只发给施法者本人，客户端在坐标处放粒子
 *    （粒子自带一分钟到期），服务器不做任何持续同步。
 *
 * 能力一"遗痕"：按释放魔法键扫描周围（半径/概率/可查时效/CD 随 monvhua 分数分 6 档，
 *   MonvhuaFull 与创造为满档：30 格、100%、48 分钟、无 CD）。成功→显现脚印 1 分钟
 *   （施法者自己的脚印永远不可见，但照常入库供别人追踪）；
 *   失败→提示"幻视没有反应"，并删掉施法者 30 格内的全部脚印记录（防止蹲点反复刷）。
 * 能力二"寻迹"：准星对向"自己此刻看得见的脚印"按释放魔法键，掷概率回答"谁留下的、多久之前"
 *   （显示持续 1 分钟）；没对准→"请对准脚印"；失败→"幻视没有反应"。
 * 能力三"过往之影"：同样准星对向一条已显现的脚印按释放魔法键，掷概率后
 *   从脚印主人近期的"帧记录"里截取一段轨迹（锚定这条脚印前后各若干帧），
 *   打成一个 S2C 回放包发给施法者——服务端从头到尾不生成任何实体，
 *   客户端把这段轨迹的所有虚影同时摆出来，持续一分钟后结束，不再逐帧回放。
 *   分数 ≥60/70/80 → 40%/50%/60%，MonvhuaFull（或创造）→ 100%；
 *   成功后持续显示 1 分钟，期间再次按同一能力键可主动关闭；关闭或自然到期后才开始 CD。
 *   失败/查无历史立即进入 CD；没对准脚印不烧冷却，只回"请对准脚印"。
 *
 * 帧记录器（模块一）：只在"幻视的脚步"产生的时刻顺带记一帧（坐标 + 朝向 + 状态位
 *   + 两手物品快照）；玩家刚发生攻击（打实体 / 砍方块）时额外强行补记一帧。
 *   每位玩家的帧队列硬上限 320 帧（约 640 格行程），只存内存、封顶不溢出。
 *
 * 被 Silenced 沉默时三个能力都无法施放（与其他需要标签的魔法一致）；
 * 并且被沉默的"那一瞬间"，眼前已经显形的脚印、寻迹显示的名字、正在播放的虚影
 * 会一起消失（客户端粒子/虚影由空的清场包立刻抹掉，不等自己到期；
 * 失去 Vision 标签或换维度时同样清场）。
 */
public final class VisionSystem {
    private static final org.slf4j.Logger LOGGER =
        org.slf4j.LoggerFactory.getLogger("hiromagic-vision");

    public static final String VISION_TAG = "Vision";
    public static final String FULL_TAG = "MonvhuaFull";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    /** 只有带这个标签的玩家才会被记录脚印（/tag <玩家> add player）。 */
    public static final String PLAYER_TAG = "player";
    /** 记住当前选中的能力（1 遗痕 / 2 寻迹），与其他魔法一样落在记分板上。 */
    public static final String SELECTED_OBJECTIVE = "hiromagic_vsl";

    public static final int ABILITY_COUNT = 3;
    /** 一分钟的 tick 数：分桶与"持续显示一分钟"都用它。 */
    private static final int MINUTE_TICKS = 1200;
    /** 脚印保留总时长：48 分钟（48 个桶）。 */
    private static final int RETENTION_MINUTES = 48;
    /** 扫描成功/寻迹成功后的显示时长：1 分钟。 */
    private static final int DISPLAY_TICKS = MINUTE_TICKS;
    /** 扫描失败时被"抹掉"的记录半径（格）。 */
    private static final int FAIL_DELETE_RADIUS = 30;
    /** 单次扫描最多显现 / 每玩家同时在显的脚印上限（网络与内存双保险）。 */
    private static final int MAX_REVEAL_PER_SCAN = 512;
    private static final int MAX_REVEAL_HELD = 1024;
    /** 寻迹准星命中的最远距离（格）与容差（随距离放大，远处的粒子肉眼对不准）。 */
    private static final double TRACK_MAX_REACH = 40.0;
    private static final double TRACK_BASE_TOLERANCE = 0.7;
    private static final double TRACK_TOLERANCE_PER_BLOCK = 0.035;
    /** 能力三"过往之影"：普通状态在显示结束/主动关闭/失败后冷却一分钟，MonvhuaFull 为 0。 */
    private static final int GHOST_CD_SECONDS = 60;
    /** 每位玩家的帧队列硬上限：约 640 格行程；每人满队列约几十 KB，只存内存绝不无限增长。 */
    private static final int FRAME_LIMIT = 320;
    /** 攻击等"高光动作"强行补帧的最小间隔（tick），防止连点左键把行动轨迹挤掉。 */
    private static final int FORCED_FRAME_MIN_GAP = 8;
    /** 截取窗口与脚印时刻的最大容差：3 分钟。超出说明那段历史已经被挤掉了。 */
    private static final long GHOST_STALE_TICKS = 3L * MINUTE_TICKS;

    // ---- 档位：索引 0..4 按分数 0/25/45/60/80，5 = MonvhuaFull（创造视为满档） ----
    private static final int[] SCAN_RADIUS = {5, 10, 15, 20, 25, 30};
    private static final int[] SCAN_PERCENT = {20, 30, 40, 50, 60, 100};
    private static final int[] SCAN_MINUTES = {6, 12, 18, 24, 30, 48};
    private static final int[] SCAN_CD_SECONDS = {300, 240, 180, 120, 60, 0};
    private static final int[] TRACK_PERCENT = {30, 40, 50, 60, 70, 100};
    private static final int[] TRACK_CD_SECONDS = {60, 60, 60, 30, 20, 0};

    private static final Random RANDOM = new Random();
    /** 全局 tick 计数：脚印时效、分桶推进、CD 倒计时都用它（停服清零）。 */
    private static long globalTick;

    /** 每个维度一套独立的脚印库（主世界/下界/末端的坐标不能互相污染）。 */
    private static final Map<ResourceKey<Level>, DimStore> STORES = new HashMap<>();
    /** 每位玩家"上一个脚印"的位置与维度：离它 2 格以内不再记录（降采样）。 */
    private static final Map<UUID, LastSpot> LAST_SPOT = new HashMap<>();
    /** 玩家当前维度快照：换维度时把本地已显现的脚印清掉（粒子不该跨维度残留）。 */
    private static final Map<UUID, ResourceKey<Level>> PLAYER_DIM = new HashMap<>();
    private static final Map<UUID, Integer> SELECTED_MEMORY = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    /** CD 剩余 tick：[0]=遗痕，[1]=寻迹，[2]=过往之影。 */
    private static final Map<UUID, int[]> COOLDOWNS = new HashMap<>();
    /** 成功施放后仍在持续中的能力；能力结束时才把 pendingCooldownTicks 写入 CD。 */
    private static final Map<UUID, ActiveSkill[]> ACTIVE_SKILLS = new HashMap<>();
    /** 此刻在这个玩家眼前显现着的脚印（能力二/三的"对准目标"也只能从这份名单里找）。 */
    private static final Map<UUID, List<Revealed>> REVEALED = new HashMap<>();
    /** 寻迹成功后的展示文本与其剩余秒数（HUD 持续一分钟）。 */
    private static final Map<UUID, TrackInfo> TRACK_INFO = new HashMap<>();
    /** 模块一：每位玩家的帧队列（录像带）。入队即封顶，人下线也保留供离线回放，停服清零。 */
    private static final Map<UUID, ArrayDeque<Frame>> FRAMES = new HashMap<>();
    /** 皮肤快照（textures 属性的 value/signature）：随帧记录顺手缓存，离线玩家也能还原。 */
    private static final Map<UUID, String[]> SKINS = new HashMap<>();
    /** 谁的屏幕上还挂着一段没放完的虚影：被沉默/换维度时要补发清场包。 */
    private static final Set<UUID> GHOST_SEEN = new HashSet<>();

    private VisionSystem() {
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        globalTick++;
        // 分桶推进：把 48 分钟前那一桶整体从空间表摘掉（开销均摊到每一分钟）
        long minute = globalTick / MINUTE_TICKS;
        for (DimStore store : STORES.values()) {
            store.advanceTo(minute);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            try {
                recordMovement(player);
                tickCooldowns(player);
                tickActiveSkills(player);
                tickRevealed(player);
                tickTrackInfo(player);
                tickSilencePurge(player);
                syncIfChanged(player);
            } catch (Throwable t) {
                // 单个玩家的幻视数据出错只跳过他这一 tick：绝不能把服务端 tick 打断，
                // 否则表现就是"所有魔法键都没反应"（内嵌服务端被这一下带停）。
                LOGGER.error("幻视：处理玩家 {} 的每 tick 数据时异常，已跳过该玩家本 tick。",
                    player.getGameProfile().getId(), t);
            }
        }
    }

    /**
     * 被沉默（或失去 Vision 标签）时：眼前已显形的脚印和寻迹的名字当场消失。
     * 不靠"转变瞬间"的边沿检测——沉默期间只要服务端还挂着显形数据就直接清掉，
     * 寻迹文本随状态包同步清空（stateKey 变化会触发 syncIfChanged）。
     */
    private static void tickSilencePurge(ServerPlayer player) {
        if (canUse(player)) return;
        UUID uuid = player.getUUID();
        List<Revealed> list = REVEALED.get(uuid);
        if (list != null && !list.isEmpty()) {
            REVEALED.remove(uuid);
            // 空 footprints 包 = 客户端清场指令：粒子立刻消失，不等自然到期
            ServerPlayNetworking.send(player, new VisionFootprintsPayload(new float[0], new float[0]));
        }
        TRACK_INFO.remove(uuid);
        purgeGhost(player);
        interruptActive(player);
    }

    /** 沉默/失去标签/换维度时：正在施法者屏幕上播放的"过往之影"也立刻销毁（空帧回放包=清场）。 */
    private static void purgeGhost(ServerPlayer player) {
        if (GHOST_SEEN.remove(player.getUUID())) {
            ServerPlayNetworking.send(player, VisionGhostPayload.clear());
        }
    }

    /** 沉默会强制结束正在运行的能力，并按“关闭”规则从此刻开始转 CD。 */
    private static void interruptActive(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ActiveSkill[] active = ACTIVE_SKILLS.remove(uuid);
        if (active == null) return;
        for (int i = 0; i < active.length; i++) {
            ActiveSkill skill = active[i];
            if (skill == null) continue;
            endVisual(player, i, false);
            startCooldown(player, i, skill.pendingCooldownTicks);
        }
    }

    /**
     * 降采样记录：落地 + 离上一个脚印水平距离 > 2 格，才留一个新脚印。
     * 用户要求：只有带 "player" 标签的玩家才会留下脚印——没标签的人照常走动，
     * 但一个脚印都不入库（锚点仍跟着更新，保证拿到标签后的间距正确）。
     */
    private static void recordMovement(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ResourceKey<Level> dim = player.level().dimension();
        Vec3 pos = player.position();
        LastSpot last = LAST_SPOT.get(uuid);
        if (last == null || !last.dim.equals(dim)) {
            // 首次入场 / 刚换维度：只锚定位置，不补记脚印（跨维度瞬移不该留下"闪现轨迹"）；
            // 帧队列同步作废——上一个维度/上一次在线的轨迹不该被接进这一条里
            LAST_SPOT.put(uuid, new LastSpot(dim, pos.x, pos.y, pos.z));
            FRAMES.remove(uuid);
            return;
        }
        if (!player.isAlive()) return;
        boolean swimming = player.isSwimming();
        if (!player.onGround() && !swimming) return;
        double dx = pos.x - last.x;
        double dz = pos.z - last.z;
        if (dx * dx + dz * dz < 4.0) return;
        if (!player.getTags().contains(PLAYER_TAG)) {
            // 无 player 标签：不入库，但把锚点挪到脚下，别让"入标签瞬间"补出一个旧脚印
            LAST_SPOT.put(uuid, new LastSpot(dim, pos.x, pos.y, pos.z));
            return;
        }
        LAST_SPOT.put(uuid, new LastSpot(dim, pos.x, pos.y, pos.z));
        if (swimming) {
            // 游泳/趴行只补一帧姿态，不伪造地面脚印。
            pushFrame(player, false);
            return;
        }
        DimStore store = STORES.computeIfAbsent(dim, k -> new DimStore(globalTick / MINUTE_TICKS));
        store.add(uuid, player.getDisplayName(), pos.x, pos.y, pos.z, globalTick);
        // 模块一："幻视自带记录行为"——脚步落下的同一时刻顺带记一帧（不额外加采样频率）
        pushFrame(player, false);
    }

    private static void tickCooldowns(ServerPlayer player) {
        int[] cds = COOLDOWNS.get(player.getUUID());
        if (cds == null) return;
        if (cds[0] > 0) cds[0]--;
        if (cds[1] > 0) cds[1]--;
        // MonvhuaFull 下能力三始终无 CD；中途获得标签也立即清掉旧 CD。
        if (hasFull(player)) cds[2] = 0;
        else if (cds[2] > 0) cds[2]--;
        if (cds[0] == 0 && cds[1] == 0 && cds[2] == 0) COOLDOWNS.remove(player.getUUID());
    }

    /** 持续能力到期：先结束画面，再从此刻开始倒 CD。 */
    private static void tickActiveSkills(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ActiveSkill[] active = ACTIVE_SKILLS.get(uuid);
        if (active == null) return;
        boolean changed = false;
        for (int i = 0; i < active.length; i++) {
            ActiveSkill skill = active[i];
            if (skill == null || skill.expireTick > globalTick) continue;
            active[i] = null;
            startCooldown(player, i, skill.pendingCooldownTicks);
            endVisual(player, i, false);
            changed = true;
        }
        if (changed) {
            if (active[0] == null && active[1] == null && active[2] == null) ACTIVE_SKILLS.remove(uuid);
            sync(player);
        }
    }

    /** 结束一项能力的客户端/服务端显示；manual=true 时代表玩家主动关闭。 */
    private static void endVisual(ServerPlayer player, int ability, boolean manual) {
        UUID uuid = player.getUUID();
        if (ability == 0) {
            List<Revealed> list = REVEALED.remove(uuid);
            if (list != null && !list.isEmpty()) {
                ServerPlayNetworking.send(player, new VisionFootprintsPayload(new float[0], new float[0]));
            }
        } else if (ability == 1) {
            TRACK_INFO.remove(uuid);
        } else if (ability == 2) {
            if (GHOST_SEEN.remove(uuid)) ServerPlayNetworking.send(player, VisionGhostPayload.clear());
        }
    }

    /** 只有能力真正结束后才设置冷却；失败则由施法入口直接调用此方法。 */
    private static void startCooldown(ServerPlayer player, int ability, int ticks) {
        // MonvhuaFull 下能力三无 CD，即使是在持续期间刚获得该标签也不补一段旧 CD。
        if (ticks <= 0 || (ability == 2 && hasFull(player))) return;
        int[] cds = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new int[3]);
        cds[ability] = Math.max(cds[ability], ticks);
    }

    /**
     * 主动关闭当前选中的持续能力：清掉显示并从此刻开始转 CD。
     * 返回 true 表示确实关闭了一项正在生效的能力。
     * 注意 ability 是 1 基（1 遗痕 / 2 寻迹 / 3 过往之影），台账数组是 0 基——
     * 之前直接拿 ability 当下标：再按"遗痕"查的是寻迹的槽位（关不掉，反而重新施放、
     * 重置持续时间、重掷概率再找一遍脚印），按"过往之影"更是直接越界抛异常，
     * 整条能力看起来彻底失效（本 bug 修复）。
     */
    private static boolean deactivateActive(ServerPlayer player, int ability) {
        ActiveSkill[] active = ACTIVE_SKILLS.get(player.getUUID());
        int slot = ability - 1;
        if (active == null || slot < 0 || slot >= active.length || active[slot] == null) return false;
        ActiveSkill skill = active[slot];
        active[slot] = null;
        if (active[0] == null && active[1] == null && active[2] == null) ACTIVE_SKILLS.remove(player.getUUID());
        endVisual(player, slot, true);
        startCooldown(player, slot, skill.pendingCooldownTicks);
        GeneratedMod.feedback(player, "已关闭：" + abilityName(ability), true);
        sync(player);
        return true;
    }

    private static String abilityName(int ability) {
        return switch (ability) {
            case 1 -> "遗痕";
            case 2 -> "寻迹";
            default -> "过往之影";
        };
    }

    /**
     * 成功施放后登记持续状态。冷却不会在这里开始，而是等到到期/主动关闭。
     */
    private static void activate(ServerPlayer player, int ability, int pendingCooldownTicks) {
        ActiveSkill[] active = ACTIVE_SKILLS.computeIfAbsent(player.getUUID(), k -> new ActiveSkill[ABILITY_COUNT]);
        active[ability] = new ActiveSkill(globalTick + DISPLAY_TICKS, pendingCooldownTicks);
    }

    /**
     * 入队一帧（模块一的核心采样点）：坐标、视角、状态位、两手物品快照。
     * forced=1（攻击等高光动作）时补上"正在挥剑"位，并受最小间隔节流，
     * 防止连点左键一两分钟就把真正的行动轨迹从队列里挤光。
     */
    private static void pushFrame(ServerPlayer player, boolean forced) {
        if (!player.getTags().contains(PLAYER_TAG)) return;
        if (!player.isAlive()) return;
        UUID uuid = player.getUUID();
        ArrayDeque<Frame> deque = FRAMES.computeIfAbsent(uuid, k -> new ArrayDeque<>());
        if (forced && !deque.isEmpty() && globalTick - deque.peekLast().tick < FORCED_FRAME_MIN_GAP) return;
        byte mask = 0;
        if (player.isShiftKeyDown()) mask |= VisionGhostPayload.MASK_SNEAK;
        if (player.isSprinting()) mask |= VisionGhostPayload.MASK_SPRINT;
        if (!player.onGround()) mask |= VisionGhostPayload.MASK_AIRBORNE;
        if (forced || player.swinging || player.attackAnim > 0.0F) {
            mask |= VisionGhostPayload.MASK_SWING;
        }
        // 这些位不是为了继续播放，而是让客户端把这一帧冻结成更有动作感的姿势。
        if (player.isSprinting() || Math.abs(player.getDeltaMovement().x) > 0.02
            || Math.abs(player.getDeltaMovement().z) > 0.02) {
            mask |= VisionGhostPayload.MASK_MOVING;
        }
        if (player.isSwimming()) {
            mask |= VisionGhostPayload.MASK_SWIMMING;
        }
        Vec3 pos = player.position();
        deque.addLast(new Frame(globalTick, (float) pos.x, (float) pos.y, (float) pos.z,
            player.getYRot(), player.getXRot(), mask,
            player.getMainHandItem().copy(), player.getOffhandItem().copy()));
        while (deque.size() > FRAME_LIMIT) deque.pollFirst();
        // 皮肤快照：同一次会话里档案对象不变，只缓存第一次（换服重进会重建）
        SKINS.computeIfAbsent(uuid, k -> extractSkin(player));
    }

    /** 高光动作补帧入口（GeneratedMod 的攻击/挖掘事件注册到这里）。 */
    public static void onHighlight(ServerPlayer player) {
        // 旁观者中央闸（本 bug 修复）：幽灵态的"攻击"事件不给幻视补帧（本不该到这，兜底）
        if (player.isSpectator()) return;
        pushFrame(player, true);
    }

    private static String[] extractSkin(ServerPlayer player) {
        String value = "";
        String signature = "";
        try {
            com.mojang.authlib.GameProfile profile = player.getGameProfile();
            if (profile != null) {
                for (com.mojang.authlib.properties.Property property : profile.getProperties().get("textures")) {
                    value = property.value() == null ? "" : property.value();
                    signature = property.signature() == null ? "" : property.signature();
                    break;
                }
            }
        } catch (Throwable t) {
            // 拿不到皮肤不影响回放（客户端退回默认皮肤），这里静默降级
            LOGGER.warn("幻视：读取玩家皮肤档案失败（按默认皮肤回放）", t);
        }
        return new String[]{value, signature};
    }

    /** 显现名单里过期的条目当场回收（一分钟一到，服务端视角与准星判定同时失效）。 */
    private static void tickRevealed(ServerPlayer player) {
        List<Revealed> list = REVEALED.get(player.getUUID());
        ResourceKey<Level> dim = player.level().dimension();
        if (!dim.equals(PLAYER_DIM.get(player.getUUID()))) {
            // 换了维度：眼前这批脚印属于上一个维度，直接清空（客户端会同步收到空包）
            PLAYER_DIM.put(player.getUUID(), dim);
            if (list != null && !list.isEmpty()) {
                list.clear();
                ServerPlayNetworking.send(player, new VisionFootprintsPayload(new float[0], new float[0]));
            }
            purgeGhost(player);
            interruptActive(player);
            return;
        }
        if (list == null) {
            PLAYER_DIM.putIfAbsent(player.getUUID(), dim);
            return;
        }
        PLAYER_DIM.putIfAbsent(player.getUUID(), dim);
        boolean changed = list.removeIf(revealed -> revealed.expireTick <= globalTick);
        if (changed && list.isEmpty()) REVEALED.remove(player.getUUID());
    }

    private static void tickTrackInfo(ServerPlayer player) {
        TrackInfo info = TRACK_INFO.get(player.getUUID());
        if (info != null && info.expireTick <= globalTick) TRACK_INFO.remove(player.getUUID());
    }

    // ---------------------------------------------------------------- 施法入口

    /** 释放魔法键按下沿：选中并施放；持续中的同一能力再次按下会主动关闭。 */
    public static void cast(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.VISION_ITEM)) return;
        if (ability < 1 || ability > ABILITY_COUNT) return;
        try {
            castInternal(player, ability);
        } catch (Throwable t) {
            // 施法中途出意外：一定要给玩家一声"没吃进去"的反馈，并把这条能力的冷却清掉，
            // 否则能力三一旦在异常路径上留下半个状态，就会看起来"彻底坏了、按键全哑"。
            LOGGER.error("幻视：玩家 {} 施放能力 {} 时异常（本次按失败处理）",
                player.getGameProfile().getId(), ability, t);
            GHOST_SEEN.remove(player.getUUID());
            ActiveSkill[] active = ACTIVE_SKILLS.get(player.getUUID());
            if (active != null) active[ability - 1] = null;
            GeneratedMod.feedback(player, "幻视没有反应", false);
            sync(player);
        }
    }

    private static void castInternal(ServerPlayer player, int ability) {
        setSelected(player, ability);
        // 旁观者中央闸（本 bug 修复）：纵深防御——包入口已拦一道，这里再兜一层
        if (player.isSpectator()) {
            GeneratedMod.feedback(player, "旁观者模式下无法使用魔法", false);
            sync(player);
            return;
        }
        if (!player.getTags().contains(VISION_TAG)) {
            GeneratedMod.feedback(player, "幻视魔法需要 Vision 标签", false);
            sync(player);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            GeneratedMod.feedback(player, "幻视魔法已被沉默", false);
            sync(player);
            return;
        }
        // 同一能力再次按下就是主动关闭：先清画面，再从这一刻开始转 CD。
        if (deactivateActive(player, ability)) return;

        int[] cds = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new int[3]);
        int tier = tier(player);
        if (cds[ability - 1] > 0) {
            GeneratedMod.feedback(player, abilityName(ability) + "冷却中：还要 "
                + Mth.ceil(cds[ability - 1] / 20.0f) + " 秒", false);
            sync(player);
            return;
        }
        if (ability == 1) {
            if (scan(player, tier)) {
                activate(player, 0, SCAN_CD_SECONDS[tier] * 20);
            } else {
                // 扫描失败：按用户要求立即进入 CD。
                startCooldown(player, 0, SCAN_CD_SECONDS[tier] * 20);
            }
        } else if (ability == 2) {
            int result = track(player, tier);
            if (result == 2) {
                activate(player, 1, TRACK_CD_SECONDS[tier] * 20);
            } else if (result == 1) {
                // 已经指向脚印但概率失败：立即进入 CD；没有指向目标则不烧 CD。
                startCooldown(player, 1, TRACK_CD_SECONDS[tier] * 20);
            }
        } else {
            int result = replay(player);
            int cooldown = hasFull(player) ? 0 : GHOST_CD_SECONDS * 20;
            if (result == 2) {
                activate(player, 2, cooldown);
            } else if (result == 1) {
                // 命中目标但回放失败：立即进入 CD；能力三满档则仍然无 CD。
                startCooldown(player, 2, cooldown);
            }
        }
        sync(player);
    }

    /** 轮盘选中（只改"释放魔法键作用在哪个能力"，不施放）。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability < 1 || ability > ABILITY_COUNT) return;
        if (player.isSpectator()) return; // 旁观者中央闸（纵深防御）：幽灵态连"选中"都不动
        if (!player.getTags().contains(VISION_TAG) || player.getTags().contains(SILENCED_TAG)) {
            sync(player);
            return;
        }
        setSelected(player, ability);
        player.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
            net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.25f);
        sync(player);
    }

    // ---------------------------------------------------------------- 能力一：遗痕

    /** 返回 true 表示扫描成功，false 表示扫描失败。 */
    private static boolean scan(ServerPlayer player, int tier) {
        int radius = SCAN_RADIUS[tier];
        int percent = SCAN_PERCENT[tier];
        long ageLimit = (long) SCAN_MINUTES[tier] * MINUTE_TICKS;
        List<Footprint> hits = new ArrayList<>();
        DimStore store = STORES.get(player.level().dimension());
        if (store != null) {
            Vec3 origin = player.position();
            int cx = Mth.floor(origin.x) >> 4;
            int cz = Mth.floor(origin.z) >> 4;
            int offset = (radius >> 4) + 1; // 半径 5~15 用 3x3 区块，20~30 用 5x5
            double radiusSq = (double) radius * radius;
            outer:
            for (int dx = -offset; dx <= offset; dx++) {
                for (int dz = -offset; dz <= offset; dz++) {
                    List<Footprint> list = store.spatial.get(ChunkPos.asLong(cx + dx, cz + dz));
                    if (list == null) continue;
                    for (Footprint fp : list) {
                        // 用户要求：幻视玩家看不见自己的脚印（脚印照常被记录，别人仍能追踪）
                        if (player.getUUID().equals(fp.ownerUuid)) continue;
                        double ddx = fp.x - origin.x;
                        double ddy = fp.y - origin.y;
                        double ddz = fp.z - origin.z;
                        if (ddx * ddx + ddy * ddy + ddz * ddz > radiusSq) continue;
                        if (globalTick - fp.createdTick > ageLimit) continue;
                        if (RANDOM.nextInt(100) < percent) {
                            hits.add(fp);
                            if (hits.size() >= MAX_REVEAL_PER_SCAN) break outer;
                        }
                    }
                }
            }
        }
        if (hits.isEmpty()) {
            // 失败：抹掉周围 30 格内的全部记录，蹲在原地反复刷是刷不出来的
            deleteNearby(player);
            // 顺带把眼前还挂着的显形一并抹掉：记录都没了，显示不该留着（防蹲点语义，本 bug 修复）
            List<Revealed> stale = REVEALED.remove(player.getUUID());
            if (stale != null && !stale.isEmpty()) {
                ServerPlayNetworking.send(player, new VisionFootprintsPayload(new float[0], new float[0]));
            }
            GeneratedMod.feedback(player, "幻视没有反应", false);
            return false;
        }
        // 正常路径下这里必然没有旧显形（激活期间再按=关闭，不会再施放）；
        // 保险起见先清一遍，绝不允许"每次重按叠加一批"把脚印一个个刷出来。
        List<Revealed> list = new ArrayList<>();
        REVEALED.put(player.getUUID(), list);
        float[] xyz = new float[hits.size() * 3];
        float[] ages = new float[hits.size()];
        for (int i = 0; i < hits.size(); i++) {
            Footprint fp = hits.get(i);
            list.add(new Revealed(fp.x, fp.y, fp.z, fp.owner, fp.ownerUuid, fp.createdTick,
                globalTick + DISPLAY_TICKS));
            xyz[i * 3] = fp.x;
            xyz[i * 3 + 1] = fp.y;
            xyz[i * 3 + 2] = fp.z;
            // 这条脚印扫描时已留下多少秒：客户端按"新旧"给光尘染黑灰色（新→浅，老→深）
            ages[i] = (globalTick - fp.createdTick) / 20.0f;
        }
        // 一次超量显现时，从最早的开始裁掉，别让某个玩家的名单无限膨胀
        while (list.size() > MAX_REVEAL_HELD) list.remove(0);
        // 单次网络包：只发给施法者本人，别人（包括脚印的主人）一无所知
        ServerPlayNetworking.send(player, new VisionFootprintsPayload(xyz, ages));
        GeneratedMod.feedback(player, "遗痕显形：看见 " + hits.size() + " 处行踪（持续 1 分钟）", true);
        return true;
    }

    /** 失败惩罚：删除施法者 30 格内（同维度）的所有脚印记录。 */
    private static void deleteNearby(ServerPlayer player) {
        DimStore store = STORES.get(player.level().dimension());
        if (store == null) return;
        Vec3 origin = player.position();
        int cx = Mth.floor(origin.x) >> 4;
        int cz = Mth.floor(origin.z) >> 4;
        int offset = (FAIL_DELETE_RADIUS >> 4) + 1;
        double radiusSq = (double) FAIL_DELETE_RADIUS * FAIL_DELETE_RADIUS;
        Set<Footprint> removed = new HashSet<>();
        for (int dx = -offset; dx <= offset; dx++) {
            for (int dz = -offset; dz <= offset; dz++) {
                long key = ChunkPos.asLong(cx + dx, cz + dz);
                List<Footprint> list = store.spatial.get(key);
                if (list == null) continue;
                list.removeIf(fp -> {
                    double ddx = fp.x - origin.x;
                    double ddy = fp.y - origin.y;
                    double ddz = fp.z - origin.z;
                    if (ddx * ddx + ddy * ddy + ddz * ddz > radiusSq) return false;
                    removed.add(fp);
                    return true;
                });
                if (list.isEmpty()) store.spatial.remove(key);
            }
        }
        // 空间表删掉还不够：48 个分钟桶仍持有同一批 Footprint，直到对应分钟过期
        // 才会释放。被"失败惩罚"删除的脚印必须同步从桶里摘掉，否则最长残留 48 分钟。
        if (removed.isEmpty()) return;
        Set<Integer> touchedSlots = new HashSet<>();
        for (Footprint fp : removed) {
            touchedSlots.add((int) Math.floorMod(fp.createdTick / MINUTE_TICKS, RETENTION_MINUTES));
        }
        for (int slot : touchedSlots) {
            List<Footprint> bucket = store.buckets[slot];
            if (bucket != null) bucket.removeIf(removed::contains);
        }
    }

    // ---------------------------------------------------------------- 能力二：寻迹

    /**
     * 寻迹施放：真正指中了脚印才算"发动了魔法"（返回 true，调用方才进入 CD）；
     * 眼前根本没有可指认的显现脚印时只回一句"请对准脚印"，不烧冷却。
     */
    /** 返回 0=未对准目标，1=对准但失败，2=成功并进入持续显示。 */
    private static int track(ServerPlayer player, int tier) {
        Revealed aim = pickAimedFootprint(player);
        if (aim == null) {
            // 没对准脚印不烧冷却：玩家可以调整准星再来
            GeneratedMod.feedback(player, "请对准脚印", false);
            return 0;
        }
        if (RANDOM.nextInt(100) < TRACK_PERCENT[tier]) {
            Component text = Component.literal("这串脚印来自 ").append(aim.owner).append(" · ")
                .append(ageText(aim.createdTick)).append("留下");
            TRACK_INFO.put(player.getUUID(), new TrackInfo(text, globalTick + DISPLAY_TICKS));
            player.displayClientMessage(text, true);
            player.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
            net.minecraft.sounds.SoundSource.PLAYERS, 0.9f, 1.15f);
            return 2;
        } else {
            GeneratedMod.feedback(player, "幻视没有反应", false);
            return 1;
        }
    }

    /**
     * 准星对向判定：在服务端按玩家视线（与客户端准星同一份 yaw/pitch，来自移动包）
     * 打一条射线，在"此刻显现着的脚印"里找被指中的那一个——容差随距离放宽，
     * 远处的粒子本来就对不准；同一条视线上取最近的。
     */
    private static Revealed pickAimedFootprint(ServerPlayer player) {
        List<Revealed> list = REVEALED.get(player.getUUID());
        if (list == null || list.isEmpty()) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 dir = player.getLookAngle();
        Revealed best = null;
        double bestT = Double.MAX_VALUE;
        for (Revealed rv : list) {
            double ox = rv.x - eye.x;
            double oy = rv.y + 0.15 - eye.y; // 粒子贴地浮起一点，判定也抬一点
            double oz = rv.z - eye.z;
            double t = ox * dir.x + oy * dir.y + oz * dir.z;
            if (t < 0.4 || t > TRACK_MAX_REACH) continue;
            double px = ox - dir.x * t;
            double py = oy - dir.y * t;
            double pz = oz - dir.z * t;
            double perpSq = px * px + py * py + pz * pz;
            double tolerance = TRACK_BASE_TOLERANCE + t * TRACK_TOLERANCE_PER_BLOCK;
            if (perpSq > tolerance * tolerance) continue;
            if (t < bestT) {
                bestT = t;
                best = rv;
            }
        }
        return best;
    }

    private static String ageText(long createdTick) {
        long ageTicks = Math.max(0, globalTick - createdTick);
        long seconds = ageTicks / 20;
        if (seconds < 60) return seconds + " 秒前";
        long minutes = (ageTicks + MINUTE_TICKS - 1) / MINUTE_TICKS; // 不足一分钟按一分钟计
        return minutes + " 分钟前";
    }

    // ---------------------------------------------------------------- 能力三：过往之影

    /**
     * 过往之影施放：准星必须对向一条此刻显现着的脚印（与寻迹同一套判定，
     * 也就天然满足了"在扫描出脚步的情况下"这一前提）。掷中概率后从脚印主人
     * 的帧队列里截取以这条脚印为锚的一段轨迹，打包发给施法者客户端：
     * 整段轨迹的所有虚影一次性同时显现，持续一分钟后一起结束；
     * 期间被沉默 / 失去 Vision 标签 / 换维度会立刻清场。
     * 返回 0=未对准目标，1=对准但失败，2=成功并进入持续显示；未对准不烧冷却。
     * 成功没有任何文字提示——虚影本身就是答复。
     */
    private static int replay(ServerPlayer player) {
        Revealed aim = pickAimedFootprint(player);
        if (aim == null) {
            GeneratedMod.feedback(player, "请对准脚印", false);
            return 0;
        }
        if (RANDOM.nextInt(100) < ghostPercent(player)) {
            VisionGhostPayload payload = buildGhost(player, aim);
            if (payload != null) {
                ServerPlayNetworking.send(player, payload);
                GHOST_SEEN.add(player.getUUID());
                // 成功不显示文字，但保留一个短促音效，让玩家知道按键已被能力三接收。
                player.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
            net.minecraft.sounds.SoundSource.PLAYERS, 0.85f, 0.92f);
                return 2;
            }
            // 掷中了但那段历史已被更新的轨迹挤掉：按"没有回应"处理，同样烧冷却
        }
        GeneratedMod.feedback(player, "幻视没有反应", false);
        return 1;
    }

    /** 用户定死的概率表：≥60/70/80 → 40%/50%/60%，MonvhuaFull（或创造）→ 100%，60 分以下 0%。 */
    private static int ghostPercent(net.minecraft.world.entity.player.Player player) {
        if (hasFull(player)) return 100;
        int score = score(player);
        if (score >= 80) return 60;
        if (score >= 70) return 50;
        if (score >= 60) return 40;
        return 0;
    }

    /**
     * 模块二的数据截取：在脚印主人的帧队列里找离这条脚印时刻最近的一帧作锚点，
     * 以它为中心取前后各若干帧（合计不超过 VisionGhostPayload.MAX_FRAMES）。
     * 队列里查不到、或锚点与脚印时刻差超过 3 分钟（说明这段历史已被挤掉）时返回 null。
     */
    private static VisionGhostPayload buildGhost(ServerPlayer player, Revealed aim) {
        ArrayDeque<Frame> deque = FRAMES.get(aim.ownerUuid);
        if (deque == null || deque.isEmpty()) return null;
        List<Frame> list = new ArrayList<>(deque);
        int anchor = -1;
        long bestDelta = Long.MAX_VALUE;
        for (int i = 0; i < list.size(); i++) {
            long delta = Math.abs(list.get(i).tick - aim.createdTick);
            if (delta < bestDelta) {
                bestDelta = delta;
                anchor = i;
            }
        }
        if (anchor < 0 || bestDelta > GHOST_STALE_TICKS) return null;
        int half = VisionGhostPayload.MAX_FRAMES / 2;
        int start = Math.max(0, anchor - half);
        int end = Math.min(list.size(), start + VisionGhostPayload.MAX_FRAMES);
        List<VisionGhostPayload.Frame> frames = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            Frame f = list.get(i);
            frames.add(new VisionGhostPayload.Frame(f.x, f.y, f.z, f.yaw, f.pitch, f.mask,
                f.mainHand, f.offHand));
        }
        String[] skin = SKINS.getOrDefault(aim.ownerUuid, new String[]{"", ""});
        return new VisionGhostPayload(aim.ownerUuid, aim.owner.getString(), skin[0], skin[1],
            frames.toArray(new VisionGhostPayload.Frame[0]));
    }

    // ---------------------------------------------------------------- 分数档位

    /** 创造模式按 MonvhuaFull 满档处理，方便单人测试。 */
    private static boolean hasFull(net.minecraft.world.entity.player.Player player) {
        return player.getAbilities().instabuild || player.getTags().contains(FULL_TAG);
    }

    private static int tier(net.minecraft.world.entity.player.Player player) {
        if (hasFull(player)) return 5;
        int score = score(player);
        if (score >= 80) return 4;
        if (score >= 60) return 3;
        if (score >= 45) return 2;
        if (score >= 25) return 1;
        return 0;
    }

    private static int score(net.minecraft.world.entity.player.Player player) {
        return player.getAbilities().instabuild ? 100 : GeneratedMod.score(player, "monvhua");
    }

    // ---------------------------------------------------------------- 生命周期

    public static void onJoin(ServerPlayer player) {
        UUID uuid = player.getUUID();
        SELECTED_MEMORY.put(uuid, selected(player));
        PLAYER_DIM.put(uuid, player.level().dimension());
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        LAST_SPOT.remove(uuid);
        PLAYER_DIM.remove(uuid);
        SELECTED_MEMORY.remove(uuid);
        LAST_SYNCED.remove(uuid);
        COOLDOWNS.remove(uuid);
        ACTIVE_SKILLS.remove(uuid);
        REVEALED.remove(uuid);
        TRACK_INFO.remove(uuid);
        GHOST_SEEN.remove(uuid);
        // 注意：帧队列与皮肤快照故意保留——人下线了，他留下的脚印还能被别人寻迹/回放
    }

    /** 停服清场：脚印/帧历史按用户要求就是纯内存数据，不该跨重启存在。 */
    public static void resetTransient() {
        STORES.clear();
        LAST_SPOT.clear();
        PLAYER_DIM.clear();
        SELECTED_MEMORY.clear();
        LAST_SYNCED.clear();
        COOLDOWNS.clear();
        ACTIVE_SKILLS.clear();
        REVEALED.clear();
        TRACK_INFO.clear();
        FRAMES.clear();
        SKINS.clear();
        GHOST_SEEN.clear();
        globalTick = 0;
    }

    // ---------------------------------------------------------------- 选择与同步

    private static int selected(net.minecraft.world.entity.player.Player player) {
        int stored = GeneratedMod.score(player, SELECTED_OBJECTIVE);
        if (stored >= 1 && stored <= ABILITY_COUNT) return stored;
        return SELECTED_MEMORY.getOrDefault(player.getUUID(), 1);
    }

    private static void setSelected(ServerPlayer player, int ability) {
        GeneratedMod.setScore(player, SELECTED_OBJECTIVE, ability);
        SELECTED_MEMORY.put(player.getUUID(), ability);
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
        boolean allowed = canUse(player);
        int tier = tier(player);
        int[] cds = COOLDOWNS.getOrDefault(player.getUUID(), new int[3]);
        ActiveSkill[] active = ACTIVE_SKILLS.get(player.getUUID());
        TrackInfo info = TRACK_INFO.get(player.getUUID());
        ServerPlayNetworking.send(player, new VisionStatePayload(
            allowed, blockReason(player), selected(player),
            Mth.ceil(cds[0] / 20.0f), Mth.ceil(cds[1] / 20.0f),
            Mth.ceil(cds[2] / 20.0f),
            activeSeconds(active, 0), activeSeconds(active, 1), activeSeconds(active, 2),
            info == null ? Component.empty() : info.text,
            info == null ? 0 : Mth.ceil((info.expireTick - globalTick) / 20.0f),
            SCAN_RADIUS[tier], SCAN_PERCENT[tier], SCAN_MINUTES[tier], TRACK_PERCENT[tier],
            ghostPercent(player)));
    }

    private static int activeSeconds(ActiveSkill[] active, int ability) {
        if (active == null || active[ability] == null) return 0;
        return Math.max(0, Mth.ceil((active[ability].expireTick - globalTick) / 20.0f));
    }

    private static boolean canUse(net.minecraft.world.entity.player.Player player) {
        // 旁观者模式一律不能用（与怪力同款 bug 修复；切旁观瞬间已显形的脚印会被 tickSilencePurge 清掉）
        return player.getTags().contains(VISION_TAG) && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    private static int blockReason(net.minecraft.world.entity.player.Player player) {
        // 0 = 正常；1 = 缺 Vision 标签；2 = 被沉默；3 = 旁观者（与客户端 GeneratedModClient.REASON_* 对应）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(VISION_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    private static String stateKey(net.minecraft.world.entity.player.Player player) {
        int[] cds = COOLDOWNS.getOrDefault(player.getUUID(), new int[3]);
        TrackInfo info = TRACK_INFO.get(player.getUUID());
        ActiveSkill[] active = ACTIVE_SKILLS.get(player.getUUID());
        int infoLeft = info == null ? 0 : Math.max(0, (int) ((info.expireTick - globalTick + 19) / 20));
        return (canUse(player) ? 1 : 0) + ":" + blockReason(player) + ":" + selected(player)
            + ":" + Mth.ceil(cds[0] / 20.0f) + ":" + Mth.ceil(cds[1] / 20.0f)
            + ":" + Mth.ceil(cds[2] / 20.0f)
            + ":" + activeSeconds(active, 0) + ":" + activeSeconds(active, 1) + ":" + activeSeconds(active, 2)
            + ":" + ghostPercent(player) + ":" + tier(player) + ":"
            + (info == null ? "" : info.text.getString()) + ":" + infoLeft;
    }

    // ---------------------------------------------------------------- 数据结构

    /** 一条脚印：坐标 float 三件套 + 主人名字 + 主人 UUID（施法者据此跳过自己的脚印）+ 记录时刻。 */
    private static final class Footprint {
        final float x, y, z;
        final Component owner;
        final UUID ownerUuid;
        final long createdTick;

        Footprint(float x, float y, float z, Component owner, UUID ownerUuid, long createdTick) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.owner = owner;
            this.ownerUuid = ownerUuid;
            this.createdTick = createdTick;
        }
    }

    /** 正在施法者眼前显现的脚印：位置 + 归属（名字/UUID/时刻）+ 自己的过期时刻。 */
    private static final class Revealed {
        final float x, y, z;
        final Component owner;
        final UUID ownerUuid;
        final long createdTick;
        final long expireTick;

        Revealed(float x, float y, float z, Component owner, UUID ownerUuid, long createdTick,
                 long expireTick) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.owner = owner;
            this.ownerUuid = ownerUuid;
            this.createdTick = createdTick;
            this.expireTick = expireTick;
        }
    }

    /** 成功施放后的持续状态：到期时才把 pendingCooldownTicks 写入冷却表。 */
    private static final class ActiveSkill {
        final long expireTick;
        final int pendingCooldownTicks;

        ActiveSkill(long expireTick, int pendingCooldownTicks) {
            this.expireTick = expireTick;
            this.pendingCooldownTicks = pendingCooldownTicks;
        }
    }

    /** 模块一的一帧：一次采样时刻玩家的全部"录像素材"（纯内存，只存最近的 FRAME_LIMIT 帧）。 */
    private static final class Frame {
        final long tick;
        final float x, y, z;
        final float yaw, pitch;
        final byte mask;
        final ItemStack mainHand;
        final ItemStack offHand;

        Frame(long tick, float x, float y, float z, float yaw, float pitch, byte mask,
              ItemStack mainHand, ItemStack offHand) {
            this.tick = tick;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.mask = mask;
            this.mainHand = mainHand;
            this.offHand = offHand;
        }
    }

    private static final class TrackInfo {
        final Component text;
        final long expireTick;

        TrackInfo(Component text, long expireTick) {
            this.text = text;
            this.expireTick = expireTick;
        }
    }

    private static final class LastSpot {
        final ResourceKey<Level> dim;
        final double x, y, z;

        LastSpot(ResourceKey<Level> dim, double x, double y, double z) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** 一个维度的脚印库：空间分组 + 48 个分钟桶。只在服务器主线程访问。 */
    private static final class DimStore {
        final Map<Long, List<Footprint>> spatial = new HashMap<>();
        @SuppressWarnings("unchecked")
        final List<Footprint>[] buckets = new List[RETENTION_MINUTES];
        long currentMinute;

        DimStore(long currentMinute) {
            this.currentMinute = currentMinute;
        }

        void add(UUID ownerUuid, Component ownerName, double x, double y, double z, long tick) {
            long chunkKey = ChunkPos.asLong(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
            Footprint fp = new Footprint((float) x, (float) y, (float) z, ownerName, ownerUuid, tick);
            spatial.computeIfAbsent(chunkKey, k -> new ArrayList<>()).add(fp);
            int slot = (int) Math.floorMod(currentMinute, RETENTION_MINUTES);
            List<Footprint> bucket = buckets[slot];
            if (bucket == null) buckets[slot] = bucket = new ArrayList<>();
            bucket.add(fp);
        }

        /** 把时间推到目标分钟：每跨一分钟，就把"48 分钟前那一桶"从空间表里整体摘除。 */
        void advanceTo(long minute) {
            while (currentMinute < minute) {
                currentMinute++;
                int slot = (int) Math.floorMod(currentMinute, RETENTION_MINUTES);
                List<Footprint> expired = buckets[slot];
                buckets[slot] = null;
                if (expired == null || expired.isEmpty()) continue;
                // 按区块分组批量删：removeIf + 恒等集合，单遍扫描，瞬间完成
                Map<Long, List<Footprint>> grouped = new HashMap<>();
                for (Footprint fp : expired) {
                    long key = ChunkPos.asLong(Mth.floor(fp.x) >> 4, Mth.floor(fp.z) >> 4);
                    grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(fp);
                }
                for (Map.Entry<Long, List<Footprint>> entry : grouped.entrySet()) {
                    List<Footprint> list = spatial.get(entry.getKey());
                    if (list == null) continue;
                    // Footprint 不重写 equals：HashSet 的哈希/比对就是"同一对象"语义，
                    // removeIf 谓词 O(1)，一分钟过期上千条也只是把它们从各列表里各扫一遍。
                    Set<Footprint> doomed = new java.util.HashSet<>(entry.getValue());
                    list.removeIf(doomed::contains);
                    if (list.isEmpty()) spatial.remove(entry.getKey());
                }
            }
        }
    }
}
