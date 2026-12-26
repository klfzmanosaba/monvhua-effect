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

import cn.blockforge.generated.modc6a83298.entity.FlyingDoorEntity;
import cn.blockforge.generated.modc6a83298.entity.ThrownWeaponEntity;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * "怪力"魔法（Power 标签）的服务端实现。
 * 与治愈魔法的关键区别：被 Silenced 沉默时连被动（快速破拆、已开启的怪力强壮）都立即失效。
 * 伤害与破拆速度随 monvhua 分数（25/60/80）与 MonvhuaFull 标签提升。
 * 注：原能力五"兹"（黑洞球）已整体迁出，更名为"茈"，归"管理员魔法一"（见 AdminMagicSystem）。
 */
public final class PowerSystem {
    private static final org.slf4j.Logger LOGGER =
        org.slf4j.LoggerFactory.getLogger("hiromagic-power");
    public static final String POWER_TAG = "Power";
    /** 与治愈共用同一定义，防止两处拼写分叉。 */
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    public static final String FULL_TAG = "MonvhuaFull";
    public static final String GUARD_TAG = "guard";
    public static final String POWER_ACTIVE = GeneratedMod.MOD_ID + ".power_active";
    public static final String POWER_SELECTED = GeneratedMod.MOD_ID + ".power_selected";
    public static final String SELECTED_OBJECTIVE = "hiromagic_psl";

    private static final int THROW_MAX_CHARGE = 20; // 投掷蓄力：1 秒拉满，和原版弓箭一个节奏
    /** 快速破拆的"中断宽容"：松手/准星飘走 30 tick 内回到同一个方块，从原进度继续。 */
    private static final int QUICK_MINE_GRACE = 30;
    private static final int GRAB_COOLDOWN = 300;    // 抱起目标后 15 秒 CD
    private static final int KICK_COOLDOWN = 10;

    private static final Map<UUID, Integer> SELECTED_MEMORY = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    private static final Map<UUID, Boolean> THROW_ACTIVE = new HashMap<>();
    private static final Map<UUID, Integer> THROW_CHARGE = new HashMap<>();
    /** 蓄力开始时主手里的物品实例：松手时先确认还是同一件才投，换手持则取消。 */
    private static final Map<UUID, ItemStack> THROW_STACK = new HashMap<>();
    private static final Map<UUID, GrabState> GRABS = new HashMap<>();
    private static final Map<UUID, Integer> GRAB_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Integer> KICK_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, QuickMine> QUICK_MINE = new HashMap<>();
    /** 快速破拆的旁路破坏正在主动触发 Fabric 破坏事件时为 true，防止本模组自己的 BEFORE 监听器把自己拦掉。 */
    private static final ThreadLocal<Boolean> SYNTHETIC_QUICK_MINE_BREAK =
        ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static boolean isSyntheticQuickMineBreak() {
        return SYNTHETIC_QUICK_MINE_BREAK.get();
    }

    private PowerSystem() {
    }

    // ---------------------------------------------------------------- 入口

    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tickPlayer(player);
            syncIfChanged(player);
        }
        GRAB_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        GRAB_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);
        KICK_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        KICK_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);
    }

    public static void onJoin(ServerPlayer player) {
        // 停服/崩溃可能把"蓄力中"标记写进了存档，进服先洗一遍
        clearThrowMarker(player);
        if (player.isUsingItem()) player.releaseUsingItem();
        SELECTED_MEMORY.put(player.getUUID(), selected(player));
        sync(player);
        GeneratedMod.sendBlacklistTo(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        SELECTED_MEMORY.remove(uuid);
        LAST_SYNCED.remove(uuid);
        THROW_ACTIVE.remove(uuid);
        THROW_CHARGE.remove(uuid);
        clearThrowMarker(player);
        if (player.isUsingItem()) player.releaseUsingItem();
        clearQuickMine(player);
        GRAB_COOLDOWNS.remove(uuid);
        KICK_COOLDOWNS.remove(uuid);
        GrabState grab = GRABS.remove(uuid);
        if (grab != null) dropHeldEntity(player.getServer(), grab);
    }

    /** 被举起的玩家下线时，在玩家数据保存前把 NoGravity 清掉并结束这次抓取。 */
    public static void onTargetDisconnect(ServerPlayer player) {
        UUID id = player.getUUID();
        Iterator<Map.Entry<UUID, GrabState>> it = GRABS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, GrabState> entry = it.next();
            if (!entry.getValue().targetId.equals(id)) continue;
            player.setNoGravity(false);
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            it.remove();
        }
    }

    /** 停服前把所有被抓起的目标放回正常重力，避免 NoGravity 被写进存档。 */
    public static void onServerStopping(MinecraftServer server) {
        for (GrabState grab : GRABS.values()) {
            LivingEntity target = findGrabTarget(server, grab);
            if (target == null) target = grab.targetRef;
            if (target != null) {
                target.setNoGravity(false);
                target.setDeltaMovement(Vec3.ZERO);
                target.hurtMarked = true;
            }
        }
        GRABS.clear();
    }

    /** 停服清场：这些全是瞬态运行状态，不该带进下一次开服。 */
    public static void resetTransient() {
        GRABS.clear();
        QUICK_MINE.clear();
        THROW_ACTIVE.clear();
        THROW_CHARGE.clear();
        THROW_STACK.clear();
        GRAB_COOLDOWNS.clear();
        KICK_COOLDOWNS.clear();
    }

    /** 释放魔法键（侧键5 通道）边沿：服务端按当前选中技能分流。能力二在客户端另发 KickDoorPayload，这里不管。 */
    public static void onButton5(ServerPlayer player, boolean pressed) {
        if (!canUse(player)) return;
        int selected = selected(player);
        switch (selected) {
            case 3 -> onThrowCharge(player, pressed);
            case 4 -> {
                if (pressed) grabOrThrow(player);
            }
            default -> { }
        }
    }

    /** 能力二：空手准星对着门/活板门，按释放魔法键。 */
    public static void kickDoor(ServerPlayer player, BlockPos pos) {
        if (!canUse(player) || selected(player) != 2) return;
        if (!player.getMainHandItem().isEmpty()) return;
        if (KICK_COOLDOWNS.containsKey(player.getUUID())) return;
        if (!(player.level() instanceof ServerLevel world)) return;
        BlockPos base = pos.immutable();
        if (player.distanceToSqr(base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 0.5) > 36.0) return;
        BlockState state = world.getBlockState(base);
        boolean isDoor = state.getBlock() instanceof DoorBlock;
        if (!isDoor && !(state.getBlock() instanceof TrapDoorBlock)) return;

        // 点在门的上半扇：换算到下半扇统一处理，免得只飞走"半扇门"
        if (isDoor && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = base.below();
            BlockState belowState = world.getBlockState(below);
            if (belowState.getBlock() instanceof DoorBlock && belowState.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                base = below.immutable();
                state = belowState;
            }
        }
        // 门占两格：找到上半扇（如果准星本来就点在下半扇）
        BlockPos upper = BlockPos.ZERO;
        BlockState upperState = null;
        if (isDoor) {
            BlockPos above = base.above();
            BlockState aboveState = world.getBlockState(above);
            if (aboveState.getBlock() instanceof DoorBlock && aboveState.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
                upper = above.immutable();
                upperState = aboveState;
            }
        }

        // 禁行方块管制：带 player 标签的人不能把禁区里的门（含上下两扇任一半）暴力踢飞。
        // 放在冷却写入之前——被拦不烧冷却，挪个目标马上能再试；短路 && 保证只响一次否决提示。
        if (!NoEntrySystem.allowMagicBreak(world, player, base)
            || (upperState != null && !NoEntrySystem.allowMagicBreak(world, player, upper))) return;

        KICK_COOLDOWNS.put(player.getUUID(), KICK_COOLDOWN);
        ItemStack drop = new ItemStack(state.getBlock().asItem());
        // 关键：用 removeBlock 而不是 breakBlock —— removeBlock 走的是纯 setBlockState 路径，
        // 任何情况下都不会生成掉落物；整扇门只有被踢飞的那一件，数量不再翻倍。
        if (upperState != null) {
            world.addDestroyBlockEffect(upper, upperState);
            world.removeBlock(upper, false);
        }
        world.addDestroyBlockEffect(base, state);
        world.removeBlock(base, false);
        // 双保险：同 tick 内门口附近若仍冒出同款门的掉落物（别的联动路径漏出来的），直接吞掉
        sweepDuplicateDrops(world, base, drop.getItem());
        if (upperState != null) sweepDuplicateDrops(world, upper, drop.getItem());

        // 起跳方向：玩家视线的水平分量 + 固定上抬。水平分量退化（正俯视/仰视）时用朝向补，
        // 否则门会在原地拍地板、被主人立刻吸走——就是"只见破坏动画不见门飞出去"的老问题。
        Vec3 look = player.getLookAngle();
        double hx = look.x;
        double hz = look.z;
        double flat = Math.sqrt(hx * hx + hz * hz);
        if (flat < 0.08) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            hx = -Mth.sin(yaw);
            hz = Mth.cos(yaw);
            flat = Math.sqrt(hx * hx + hz * hz);
        }
        // 破门接近平射，只保留很小的上抬，避免门板高高抛起。
        Vec3 dir = new Vec3(hx / flat, 0.15, hz / flat).normalize();
        double speed = 0.95 + 0.08 * (strengthTier(player) - 1);
        // 生成点沿视线方向推离门框，避免贴着门框/地面第 1 tick 就判定命中；
        // 门是两格高，整扇门的"重心"在 base 上方一格。
        double centerY = base.getY() + (isDoor ? 1.0 : 0.5);
        Vec3 spawnAt = new Vec3(base.getX() + 0.5, centerY, base.getZ() + 0.5)
            .add(dir.scale(0.55));
        FlyingDoorEntity door = new FlyingDoorEntity(world,
            spawnAt.x, spawnAt.y, spawnAt.z, drop, player, damageMult(player));
        door.setDeltaMovement(dir.x * speed, dir.y * speed, dir.z * speed);
        door.hurtMarked = true;
        world.addFreshEntity(door);
        // 触发瞬间的"小型爆破"：纯粒子 + 音效，不走真实爆炸（不破坏方块、不产生伤害）。
        spawnSmallBlast(world, player, base.getX() + 0.5, centerY, base.getZ() + 0.5);
        // 踹门音效三件套：低沉重的"挥踢破风声"（在玩家脚下）→ 门板"闷响"（按门材质选
        // 木门/铁门/铜门的关门声，压低音调放大音量，听起来像被踹而不是被关）→ 原有碎裂声。
        player.playNotifySound(SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.62f);
        SoundType group = state.getSoundType();
        boolean copper = group == SoundType.COPPER;
        boolean metallic = copper || group == SoundType.IRON || group == SoundType.METAL;
        SoundEvent slam;
        if (isDoor) {
            if (copper) slam = SoundEvents.COPPER_DOOR_CLOSE;
            else if (metallic) slam = SoundEvents.IRON_DOOR_CLOSE;
            else slam = SoundEvents.WOODEN_DOOR_CLOSE;
        } else {
            if (copper) slam = SoundEvents.COPPER_TRAPDOOR_CLOSE;
            else if (metallic) slam = SoundEvents.IRON_TRAPDOOR_CLOSE;
            else slam = SoundEvents.WOODEN_TRAPDOOR_CLOSE;
        }
        GeneratedMod.playPrivateSound(player, slam, SoundSource.BLOCKS,
            base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 0.5, 1.2f, 0.8f);
        GeneratedMod.playPrivateSound(player, state.getSoundType().getBreakSound(), SoundSource.BLOCKS,
            base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 0.5, 1.0f, 0.85f);
    }

    /**
     * 破门而入的触发特效：爆炸音效 + 小范围爆破粒子，只做视听效果，不是真的爆炸
     * （不调 createExplosion，零破坏零伤害）。范围刻意压在门口约 1 格内：
     * 普通 EXPLOSION 粒子是烟花/凋灵骷髅头那种小爆团，比 TNT 的大火球
     * （EXPLOSION_EMITTER）小得多；音效用原版爆炸声但压小音量、拉高音调，
     * 听感是"砰"的一声小爆破，而不是 TNT 的轰天巨响。
     */
    private static void spawnSmallBlast(ServerLevel world, ServerPlayer player, double x, double y, double z) {
        // 爆团核心：中间一颗大的，旁边两颗稍错位的小闪光，模拟不规则炸开
        world.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        world.sendParticles(ParticleTypes.EXPLOSION, x + 0.32, y + 0.28, z - 0.22, 1, 0.0, 0.0, 0.0, 0.0);
        world.sendParticles(ParticleTypes.EXPLOSION, x - 0.26, y - 0.18, z + 0.3, 1, 0.0, 0.0, 0.0, 0.0);
        // 烟尘：一小团，散开半径 0.35 格
        world.sendParticles(ParticleTypes.POOF, x, y + 0.1, z, 8, 0.35, 0.35, 0.35, 0.01);
        world.sendParticles(ParticleTypes.SMOKE, x, y + 0.2, z, 5, 0.3, 0.3, 0.3, 0.008);
        // 火星：零星几点向外飘
        world.sendParticles(ParticleTypes.FLAME, x, y, z, 6, 0.45, 0.4, 0.45, 0.035);
        // 爆炸声：原版通用爆炸音效，小音量 + 高音调 = 短促的"砰"
        GeneratedMod.playPrivateSound(player, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, x, y, z, 0.6f, 1.6f);
    }

    /**
     * 踢门后同 tick 的清扫：门口 2.5 格内刚冒出来（age≤2，基本就是这一两 tick 掉的）
     * 的同款门掉落物直接丢弃。正常流程 removeBlock 不掉落，这里只是防御任何
     * 我没预料到的联动掉落路径，杜绝"踢一次门掉两份门"。
     */
    private static void sweepDuplicateDrops(ServerLevel world, BlockPos around, net.minecraft.world.item.Item item) {
        Vec3 c = Vec3.atCenterOf(around).add(0.0, 0.5, 0.0);
        AABB box = new AABB(c.x - 2.5, c.y - 2.5, c.z - 2.5, c.x + 2.5, c.y + 2.5, c.z + 2.5);
        for (net.minecraft.world.entity.item.ItemEntity entity : world.getEntitiesOfClass(
            net.minecraft.world.entity.item.ItemEntity.class, box,
            e -> e.getItem().is(item) && e.tickCount <= 2)) {
            entity.discard();
        }
    }

    /** 被动：客户端按住左键瞄着"黑名单之外"的方块（名单内的拆不动，其余统统能拆）。 */
    public static void quickMineTarget(ServerPlayer player, boolean active, BlockPos pos) {
        UUID uuid = player.getUUID();
        if (!canUse(player)) {
            clearQuickMine(player);
            return;
        }
        if (!active) {
            // 松手/开界面/准星飘走不等于放弃：先进入"暂停"，宽限期同一方块回来了就原地续挖
            QuickMine mine = QUICK_MINE.get(uuid);
            if (mine != null && !mine.paused) {
                mine.paused = true;
                mine.pauseTicks = 0;
            }
            return;
        }
        if (pos == null) {
            clearQuickMine(player);
            return;
        }
        if (!(player.level() instanceof ServerLevel world)) {
            clearQuickMine(player);
            return;
        }
        // 客户端发来的坐标在触碰方块状态之前必须先过距离/高度/已加载校验：
        // World.getBlockState 会同步加载未加载区块，不能拿伪造坐标去换区块生成。
        if (pos.getY() < world.getMinY() || pos.getY() > world.getMaxY()
            || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 20.25
            || !world.areEntitiesLoaded(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4))) {
            clearQuickMine(player);
            return;
        }
        BlockState state = world.getBlockState(pos);
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        // 黑名单语义：名单内的方块拆不动，名单外的一律放行进计时器。
        // 原版本就拆不动的方块（基岩/屏障/命令方块……硬度为负）自动等同"隐式黑名单"，
        // 不用管理员手动加——免得一个 Power 标签就把世界底给掀了。
        if (BlockBlacklistStore.contains(id) || state.getDestroySpeed(player.level(), pos) < 0) {
            clearQuickMine(player);
            return;
        }
        // 创造模式本来就能秒破任何方块（原版行为），这条计时器只服务生存/冒险；
        // 不拦掉的话"创造秒破一切"会被误认成"黑名单没生效"。
        if (player.getAbilities().instabuild) {
            clearQuickMine(player);
            return;
        }
        QuickMine mine = QUICK_MINE.get(uuid);
        if (mine != null && mine.pos.equals(pos)) {
            if (mine.paused) {
                mine.paused = false;
                mine.pauseTicks = 0;
                // 暂停期间原版的清除包可能已经把裂纹抹掉了，恢复后第一 tick 强制重发当前档位
                mine.lastStage = -2;
            }
            return;
        }
        clearQuickMine(player);
        // 禁行方块管制：要拆的格子在禁区里，起步就拒绝、不进入计时。
        // 这个入口只在客户端准星换目标时来一包，所以否决反馈天然不刷屏。
        if (!NoEntrySystem.allowMagicBreak(player.level(), player, pos)) return;
        // 起步就把"需要多久"定死：中途急迫/疲劳、甚至分数变化都不会改变这次破拆时长
        QUICK_MINE.put(uuid, new QuickMine(pos.immutable(), mineTicks(player)));
        // 每次接管都明确告知拆的是哪一格、什么方块：
        // 只有"没进黑名单、且原版拆得动"的方块会走到这一行——核对生效范围看这行提示就够了
        player.displayClientMessage(Component.literal("暴力拆卸：" +
            BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(pos).getBlock()) + " @ " + pos.toShortString()), true);
    }

    /** 结束/放弃一次快速破拆：抹掉服务端驱动的裂纹进度。 */
    private static void clearQuickMine(ServerPlayer player) {
        QuickMine mine = QUICK_MINE.remove(player.getUUID());
        if (mine != null && mine.lastStage >= 0 && player.level() instanceof ServerLevel world) {
            world.destroyBlockProgress(player.getId(), mine.pos, -1);
        }
    }

    /**
     * 黑名单界面按 \ 打开时请求当前列表；管理员的添加/移除在这里校验。
     * 注意：调名单只看管理员权限（OP 等级 ≥2），跟有没有 Power 标签、是否被沉默全都无关。
     */
    public static void handleBlacklistEdit(MinecraftServer server, ServerPlayer player, BlacklistEditPayload payload) {
        if (payload.action() == BlacklistEditPayload.ACTION_REQUEST) {
            // 只有管理员会被回发列表（客户端收到列表才开窗），非管理员只给一句提示。
            if (!player.hasPermissions(2)) {
                player.displayClientMessage(Component.literal("只有管理员可以打开和调节快速破拆黑名单"), true);
                ServerPlayNetworking.send(player, new BlacklistResultPayload(
                    BlacklistResultPayload.KIND_NO_PERMISSION, ""));
                return;
            }
            GeneratedMod.sendBlacklistTo(player);
            return;
        }
        if (!player.hasPermissions(2)) {
            player.displayClientMessage(Component.literal("只有管理员可以修改快速破拆黑名单"), true);
            ServerPlayNetworking.send(player, new BlacklistResultPayload(
                BlacklistResultPayload.KIND_NO_PERMISSION, payload.blockId()));
            return;
        }
        if (payload.action() == BlacklistEditPayload.ACTION_ADD) {
            String id = BlockBlacklistStore.normalize(payload.blockId());
            int kind;
            String reportId;
            if (id == null) {
                player.displayClientMessage(Component.literal("方块 ID 无效（例：minecraft:oak_door）"), true);
                kind = BlacklistResultPayload.KIND_INVALID;
                reportId = payload.blockId().trim();
            } else if (BlockBlacklistStore.contains(id)) {
                kind = BlacklistResultPayload.KIND_ALREADY;
                reportId = id;
            } else if (BlockBlacklistStore.isFull()) {
                kind = BlacklistResultPayload.KIND_FULL;
                reportId = id;
            } else if (BlockBlacklistStore.add(id)) {
                kind = BlacklistResultPayload.KIND_ADDED;
                reportId = id;
            } else {
                kind = BlacklistResultPayload.KIND_ALREADY;
                reportId = id;
            }
            ServerPlayNetworking.send(player, new BlacklistResultPayload(kind, reportId));
        } else if (payload.action() == BlacklistEditPayload.ACTION_REMOVE) {
            String id = payload.blockId().trim().toLowerCase();
            if (BlockBlacklistStore.remove(id)) {
                ServerPlayNetworking.send(player, new BlacklistResultPayload(
                    BlacklistResultPayload.KIND_REMOVED, id));
            }
        }
        GeneratedMod.broadcastBlacklist(server);
    }

    /**
     * 服务端 mixin 查询：该玩家在这个方块上正有快速破拆计时（含暂停宽限期）。
     * 为 true 时原版挖掘路径不再广播自己的裂纹档位——档位归计时器管，
     * 急迫 / 挖掘疲劳的快慢都不许来抢这条显示通道。
     */
    public static boolean ownsQuickMineCracks(ServerPlayer player, BlockPos pos) {
        QuickMine mine = QUICK_MINE.get(player.getUUID());
        return mine != null && mine.pos.equals(pos);
    }

    /**
     * 破坏事件把关用：这一格此刻正被计时器"活生生地"接管吗（暂停宽限期不算）。
     * 只有计时器真在跑的时候才屏蔽原版挖掘——计时器因任何原因没跑起来
     * （名单副本没同步到这个客户端、被沉默了一瞬……），就退回原版速度照常能挖，
     * 绝不让"接管"变成"谁都拆不动"。黑名单内的方块本就不归计时器管，原版挖掘不受影响。
     */
    public static boolean hasActiveQuickMine(ServerPlayer player, BlockPos pos) {
        QuickMine mine = QUICK_MINE.get(player.getUUID());
        return mine != null && !mine.paused && mine.pos.equals(pos);
    }

    // ---------------------------------------------------------------- 开关与选择

    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.POWER_ITEM)) return;
        if (ability < 1 || ability > 4) return;
        if (!player.getTags().contains(POWER_TAG)) {
            GeneratedMod.feedback(player, "怪力魔法需要 Power 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            deactivateAll(player);
            GeneratedMod.feedback(player, "怪力魔法已被沉默", false);
            sync(player);
            return;
        }
        if (!isUnlocked(player, ability)) {
            GeneratedMod.feedback(player, "这个技能尚未解锁", false);
            return;
        }
        setSelected(player, ability);
        // 能力二三四默认启用；开关沿只做用法提示，只有能力一是开关。
        if (ability != 1) {
            GeneratedMod.feedback(player, abilityName(ability) + "：" + usageHint(ability), true);
            sync(player);
            return;
        }
        String requested = POWER_ACTIVE + ":1";
        boolean enabled = player.getTags().contains(requested);
        if (enabled) {
            player.removeTag(requested);
            player.removeEffect(MobEffects.STRENGTH);
            GeneratedMod.feedback(player, "已关闭：怪力", false);
        } else {
            player.addTag(requested);
            GeneratedMod.feedback(player, "已启用：怪力（力量 " + strengthRoman(strengthTier(player)) + "）", true);
        }
        sync(player);
    }

    public static void select(ServerPlayer player, int ability) {
        if (!player.getTags().contains(POWER_TAG) || player.getTags().contains(SILENCED_TAG)) return;
        if (ability < 1 || ability > 4) return;
        if (!isUnlocked(player, ability)) {
            GeneratedMod.feedback(player, "这个技能尚未解锁", false);
            sync(player);
            return;
        }
        setSelected(player, ability);
        player.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45f, 0.8f);
        sync(player);
    }

    // ---------------------------------------------------------------- 分级

    public static boolean canUse(Player player) {
        // 旁观者模式整体封死：怪力的一切入口（快速破拆计时、踹门、投掷、丟人）
        // 都从这里过闸。这些能力走的是模组自己的发包，不查游戏模式的话
        // 旁观者按左键也能拆方块——之前"暴力破拆在旁观者模式生效"就是这么漏的。
        // 切进旁观的瞬间与沉默同款处理：效果当场收回、在途的蓄力/抱起全部落场，
        // 连"怪力"开关也一并关掉（deactivateAll）；切回生存/冒险后重新开启即可，
        // 选中的档位记在记分板里，不会被没收。
        return player.getTags().contains(POWER_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    private static boolean isUnlocked(Player player, int ability) {
        // 怪力现只剩 4 个技能，默认全部解锁（创造模式同样全部可用）。
        return ability >= 1 && ability <= 4;
    }

    /** 创造模式按拥有 MonvhuaFull 顶格处理：力量 V、伤害/破拆/投掷全满档。 */
    private static boolean isFull(Player player) {
        return player.getTags().contains(FULL_TAG) || player.getAbilities().instabuild;
    }

    /** 测试用的创造模式按 100 分（满档）处理。 */
    private static int score(Player player) {
        return player.getAbilities().instabuild ? 100 : GeneratedMod.score(player, "monvhua");
    }

    /** 力量等级 1..5：MonvhuaFull 直接顶满，其余按 25/60/80 分段。 */
    private static int strengthTier(Player player) {
        if (isFull(player)) return 5;
        int score = score(player);
        if (score >= 80) return 4;
        if (score >= 60) return 3;
        if (score >= 25) return 2;
        return 1;
    }

    private static String strengthRoman(int tier) {
        return switch (tier) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> "I";
        };
    }

    /** 能力二三四的伤害倍率档位；MonvhuaFull 在 80 分档之上再往上抬一截。 */
    private static double damageMult(Player player) {
        if (isFull(player)) return 2.25;
        int score = score(player);
        if (score >= 80) return 1.75;
        if (score >= 60) return 1.5;
        if (score >= 25) return 1.25;
        return 1.0;
    }

    /**
     * 快速破拆所需 tick：1 / 2 / 3 / 4 / 5（0.05s～0.25s，一律"触发即碎"）。
     * 以前按分数给 5s/4s/3s/2s/1s——泥土原版 0.75 秒就能挖掉，被"暴力破拆"接管反而
     * 要按住好几秒，体感就成了"越帮越慢"。快速破拆必须永远快过原版，
     * 分数只决定这零点几秒里的细微差距。
     */
    private static int mineTicks(Player player) {
        if (isFull(player)) return 1;
        int score = score(player);
        if (score >= 80) return 2;
        if (score >= 60) return 3;
        if (score >= 25) return 4;
        return 5;
    }

    /** 挣扎时间（秒）：普通目标 3 秒起步，MonvhuaFull/guard 目标免基础时间；再按分数与标签加时。 */
    private static int struggleSeconds(Player grabber, LivingEntity target) {
        int base = target.getTags().contains(FULL_TAG) || target.getTags().contains(GUARD_TAG) ? 0 : 3;
        int score = score(grabber);
        int bonus = 0;
        if (score > 60) bonus += 1;
        if (score > 80) bonus += 1;
        if (isFull(grabber)) bonus += 1;
        return base + bonus;
    }

    // ---------------------------------------------------------------- 玩家 tick

    private static void tickPlayer(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!canUse(player) || !player.isAlive()) {
            deactivateAll(player);
            return;
        }
        if (player.getTags().contains(POWER_ACTIVE + ":1")) {
            applyStrength(player, strengthTier(player) - 1);
        }
        tickThrowCharge(player);
        tickGrab(player);
        tickQuickMine(player);
    }

    /** 每 tick 保证"开启中的怪力"有强壮效果；关掉后效果最多自然残留 5 秒。 */
    private static void applyStrength(ServerPlayer player, int amplifier) {
        MobEffectInstance existing = player.getEffect(MobEffects.STRENGTH);
        if (existing != null && existing.getAmplifier() == amplifier && existing.getDuration() > 20) return;
        player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, amplifier, true, false, true));
    }

    private static void deactivateAll(ServerPlayer player) {
        UUID uuid = player.getUUID();
        player.getTags().removeIf(tag -> tag.startsWith(POWER_ACTIVE + ":"));
        // 只摘"怪力魔法指纹"那份强壮（ambient=true，见 applyStrength）：
        // 玩家自己喝力量药水/吃-notch 苹果获得的力量不归魔法管，不该被沉默连坐没收。
        MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
        if (strength != null && strength.isAmbient() && !strength.isVisible()
            && strength.showIcon()) {
            player.removeEffect(MobEffects.STRENGTH);
        }
        // 只有"确实在蓄力投掷"才退出使用状态——否则会把玩家正常的吃饭/拉弓一起打断
        boolean wasThrowCharging = THROW_ACTIVE.remove(uuid) != null;
        boolean hadThrowCharge = THROW_CHARGE.remove(uuid) != null | THROW_STACK.remove(uuid) != null;
        // 没有狂暴状态/蓄力/破拆/抓取时直接返回：旧版每个无 Power 标签的在线玩家
        // 每 tick 都会被 clearThrowMarker 扫一遍整个背包，纯属浪费主线程。
        if (wasThrowCharging || hadThrowCharge) {
            clearThrowMarker(player);
            if (wasThrowCharging && player.isUsingItem()) player.releaseUsingItem();
            if (wasThrowCharging) sendThrowPose(player, false);
        }
        if (QUICK_MINE.containsKey(uuid)) clearQuickMine(player);
        GrabState grab = GRABS.remove(uuid);
        if (grab != null && player.getServer() != null) dropHeldEntity(player.getServer(), grab);
    }

    private static void tickThrowCharge(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!THROW_ACTIVE.containsKey(uuid)) return;
        // 蓄力只认"选中投掷 + 手里还是当初那件物品"这两个事实，
        // 不再拿原版 isUsingItem 当门槛——那是之前"投掷完全没反应"的元凶之一：
        // 原版使用状态在极个别同步下会提前结束，把好好一次蓄力掐死在第一 tick。
        ItemStack charged = THROW_STACK.get(uuid);
        if (selected(player) != 3 || charged == null || charged.isEmpty() || charged != player.getMainHandItem()) {
            THROW_ACTIVE.remove(uuid);
            THROW_CHARGE.remove(uuid);
            clearThrowMarker(player);
            if (player.isUsingItem()) player.releaseUsingItem();
            sendThrowPose(player, false);
            return;
        }
        int charge = Math.min(THROW_MAX_CHARGE, THROW_CHARGE.getOrDefault(uuid, 0) + 1);
        THROW_CHARGE.put(uuid, charge);
    }

    private static void tickQuickMine(ServerPlayer player) {
        UUID uuid = player.getUUID();
        QuickMine mine = QUICK_MINE.get(uuid);
        if (mine == null) return;
        if (mine.paused) {
            // 暂停只等宽限期：期间不做距离/方块还在否的判定（回来时 tick 会重新校验）
            if (++mine.pauseTicks > QUICK_MINE_GRACE) clearQuickMine(player);
            return;
        }
        if (!(player.level() instanceof ServerLevel world)) {
            clearQuickMine(player);
            return;
        }
        // 先校验距离与区块加载状态，再读取方块：tickQuickMine 不能成为强制加载区块的入口
        if (player.distanceToSqr(mine.pos.getX() + 0.5, mine.pos.getY() + 0.5, mine.pos.getZ() + 0.5) > 20.25
            || !world.areEntitiesLoaded(ChunkPos.asLong(mine.pos.getX() >> 4, mine.pos.getZ() >> 4))) {
            clearQuickMine(player);
            return;
        }
        BlockState state = world.getBlockState(mine.pos);
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        // 距离收紧到原版触及（4.5 格）：客户端"准星飘到空中时保持锁定"只该保近在咫尺的那格，
        // 不该让玩家走远了还在替身后的方块计时。
        // 挖掘途中名单被改也实时生效：这一格被拉进黑名单（或变成原版不可破坏方块）→ 本次计时作废。
        if (state.isAir() || BlockBlacklistStore.contains(id) || state.getDestroySpeed(world, mine.pos) < 0) {
            clearQuickMine(player);
            return;
        }
        mine.progress++;
        // 裂纹进度完全由本计时器驱动（急迫 / 挖掘疲劳不参与）：原版破坏路径先在事件里拦掉，
        // 原版自己的裂纹档位广播也已被 mixin 静音（见 ServerPlayerInteractionManagerCrackMixin）
        int stage = Math.min(9, (int) (mine.progress * 10L / Math.max(1, mine.required)));
        if (stage != mine.lastStage) {
            world.destroyBlockProgress(player.getId(), mine.pos, stage);
            mine.lastStage = stage;
        }
        // 按用户要求：破拆过程不放粒子特效，激活提示走客户端 HUD 文字（"暴力拆卸中"）。
        if (mine.progress >= mine.required) {
            // 落手前走一次 Fabric 的玩家破坏事件：领地保护、禁行方块、目光方块等监听器
            // 都有权否决；第三方模组通过该事件做的保护不再被这条旁路绕过。
            BlockEntity blockEntity = world.getBlockEntity(mine.pos);
            boolean allowed;
            SYNTHETIC_QUICK_MINE_BREAK.set(Boolean.TRUE);
            try {
                allowed = PlayerBlockBreakEvents.BEFORE.invoker()
                    .beforeBlockBreak(world, player, mine.pos, state, blockEntity);
            } finally {
                SYNTHETIC_QUICK_MINE_BREAK.set(Boolean.FALSE);
            }
            if (!allowed) {
                PlayerBlockBreakEvents.CANCELED.invoker()
                    .onBlockBreakCanceled(world, player, mine.pos, state, blockEntity);
                clearQuickMine(player);
                return;
            }
            // 按用户要求：快速破拆触发时，只有"被拆的方块本体"不掉落（不撒方块物品），
            // 容器（箱子/木桶/熔炉/漏斗……）里的内容物照常掉落——和"创造拆箱子掉内容
            // 不掉箱子"一个观感。计时器接管方块的原版普通挖掘路径已被 PlayerBlockBreakEvents
            // 屏蔽（见 GeneratedMod），这里是唯一的破坏出口；黑名单方块走不到这一步。
            // 只取该格自己的方块实体：双箱的物品实际存在"主半格"里，拆主半格全撒、
            // 拆副半格什么都不撒（东西留在剩下的单箱里），不会出现复制。
            if (world.getBlockEntity(mine.pos) instanceof Container container && !container.isEmpty()) {
                Containers.dropContents(world, mine.pos, container);
            }
            world.destroyBlock(mine.pos, false);
            PlayerBlockBreakEvents.AFTER.invoker()
                .afterBlockBreak(world, player, mine.pos, state, blockEntity);
            // 服务端控制台留一行账：谁、拆了哪格的什么方块。以后再有人反馈
            // "拆了不该拆的方块"，翻服务器日志就能对质黑名单当时到底放了行。
            LOGGER.info("快速破拆：{} 拆除了 {} @ {}", player.getName().getString(), id, mine.pos.toShortString());
            GeneratedMod.playPrivateSound(player, state.getSoundType().getBreakSound(), SoundSource.BLOCKS,
                mine.pos.getX() + 0.5, mine.pos.getY() + 0.5, mine.pos.getZ() + 0.5, 0.8f, 1.25f);
            QUICK_MINE.remove(uuid);
            world.destroyBlockProgress(player.getId(), mine.pos, -1);
            mine.lastStage = -1;
        }
    }

    // ---------------------------------------------------------------- 能力三：投掷

    /** 投掷蓄力的输入源是释放魔法键（选中"投掷"时）：按下蓄力、松手投出。 */
    public static void onThrowCharge(ServerPlayer player, boolean pressed) {
        if (!canUse(player) || selected(player) != 3) return;
        if (pressed) startThrowCharge(player);
        else fireThrow(player);
    }

    /**
     * 无条件抹掉该玩家的蓄力痕迹（沉默/死亡/切技能/退出都会走这里，幂等）。
     * 注意：必须"换一整件干净的物品副本"塞回背包而不是原地 remove 组件——
     * 原地改组件不会触发任何同步包，客户端那份带标记的副本会永远挂着，
     * 蓄力姿态就会卡住不放（之前"没有蓄力动画 / 动画停在最后一帧"的根子）。
     */
    private static void clearThrowMarker(ServerPlayer player) {
        THROW_STACK.remove(player.getUUID());
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.has(GeneratedMod.THROW_CHARGE)) {
                ItemStack clean = stack.copy();
                clean.remove(GeneratedMod.THROW_CHARGE);
                inventory.setItem(slot, clean);
            }
        }
    }

    private static void startThrowCharge(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            GeneratedMod.feedback(player, "手里空空的：想投掷什么，就先把什么拿在主手", false);
            return;
        }
        if (stack.is(GeneratedMod.HEALING_ITEM) || stack.is(GeneratedMod.POWER_ITEM)
            || stack.is(GeneratedMod.APOCALYPSE_ITEM)) {
            GeneratedMod.feedback(player, "魔法书不能投掷：把想丢的东西拿到主手再按住释放魔法键", false);
            return;
        }
        if (player.isUsingItem()) return; // 正在吃东西/拉弓，这一下不抢
        UUID uuid = player.getUUID();
        // 关键：换一整件"带蓄力标记的物品副本"塞回主手，而不是原地给现有物品加组件。
        // 原地加组件不会触发任何同步包——客户端那份副本永远不带标记，客户端就永远
        // 不会进入蓄力姿态，这正是之前"完全看不到蓄力动画"的根因。
        // 换栈会同时触发背包同步（自己看见）和装备数据流同步（别人看见），
        // 渲染器据此把它当三叉戟蓄力：拿出手、逐渐后拉、拉满停住，松手恢复。
        ItemStack marked = stack.copyWithCount(stack.getCount());
        marked.set(GeneratedMod.THROW_CHARGE, Boolean.TRUE);
        player.getInventory().setSelectedItem(marked);
        player.inventoryMenu.broadcastChanges();
        THROW_STACK.put(uuid, marked);
        THROW_ACTIVE.put(uuid, true);
        THROW_CHARGE.put(uuid, 0);
        // 真正进入原版"使用物品"状态：原版使用逻辑靠这份带标记的栈同步所有客户端的手持姿态
        player.startUsingItem(InteractionHand.MAIN_HAND);
        sendThrowPose(player, true);
        if (isHarmlessThrow(marked)) {
            GeneratedMod.feedback(player, "提示：这不是实体方块也不是工具，丢出去不会造成伤害", false);
        }
    }

    /** 蓄力姿态的权威信号：只发给蓄力者本人，让第一人称立刻起势/收势。 */
    private static void sendThrowPose(ServerPlayer player, boolean start) {
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new ThrowPosePayload(start));
    }

    private static void fireThrow(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (THROW_ACTIVE.remove(uuid) == null) {
            clearThrowMarker(player);
            return;
        }
        Integer stored = THROW_CHARGE.remove(uuid);
        // 松手即退出原版"使用物品"状态，蓄力外观随之消失
        if (player.isUsingItem()) player.releaseUsingItem();
        sendThrowPose(player, false);
        ItemStack charged = THROW_STACK.remove(uuid);
        if (!(player.level() instanceof ServerLevel world)) {
            if (charged != null) charged.remove(GeneratedMod.THROW_CHARGE);
            return;
        }
        ItemStack held = player.getMainHandItem();
        // 蓄力过程中换了手持 / 手里已经不是当初那件：取消这次投掷，只清标记。
        if (charged == null || charged != held) {
            if (charged != null) clearThrowMarker(player);
            return;
        }
        if (held.isEmpty() || held.is(GeneratedMod.HEALING_ITEM) || held.is(GeneratedMod.POWER_ITEM)
            || held.is(GeneratedMod.APOCALYPSE_ITEM)) {
            clearThrowMarker(player);
            return;
        }
        double ratio = Math.min(1.0, (stored == null ? 0 : stored) / (double) THROW_MAX_CHARGE);

        // 先摘掉蓄力标记，再复制出要飞出去的那 1 个（投出去的东西不该带蓄力标记）
        boolean capable = isDamageCapableThrow(held);
        held.remove(GeneratedMod.THROW_CHARGE);
        ItemStack thrown = held.split(1);
        thrown.remove(GeneratedMod.THROW_CHARGE);
        // 剩下那份也要"换整件干净副本"塞回去，客户端才知道标记没了（姿态才能收起来）
        if (held.isEmpty()) {
            player.getInventory().setSelectedItem(ItemStack.EMPTY);
        } else {
            ItemStack clean = held.copyWithCount(held.getCount());
            clean.remove(GeneratedMod.THROW_CHARGE);
            player.getInventory().setSelectedItem(clean);
        }
        player.getInventory().tick();
        player.inventoryMenu.broadcastChanges();

        Vec3 look = player.getLookAngle();
        // 用户要求缩短投掷距离：之前轻点 0.9、拉满 3.0 格/tick（能飞十几格），
        // 现在轻点约 0.45、拉满约 0.85（顶天七八格），砸脚边还是砸对面墙，手感分明。
        double speed = (0.45 + 0.40 * ratio) * (isFull(player) ? 1.15 : 1.0);
        Vec3 muzzle = player.getEyePosition().add(look.scale(0.7));
        ThrownWeaponEntity weapon = new ThrownWeaponEntity(world, muzzle.x, muzzle.y, muzzle.z, thrown);
        weapon.setThrowInfo(player, damageMult(player), capable ? itemAttackBonus(thrown) : 0.0f, capable);
        weapon.setDeltaMovement(look.scale(speed));
        weapon.hurtMarked = true;
        world.addFreshEntity(weapon);
        player.playNotifySound(SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS,
            0.8f, 0.9f + (float) ratio * 0.4f);
    }

    /**
     * 物品本身攻击力对投掷伤害的加成：取主手装备位上"攻击伤害"属性的全部来源。
     * 剑、斧这类武器丢出去自然比石头疼——基础伤害取决于丢出去的到底是什么。
     */
    public static float itemAttackBonus(ItemStack stack) {
        final double[] added = {0.0};
        final double[] multiplied = {0.0};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute == Attributes.ATTACK_DAMAGE) {
                if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE) added[0] += modifier.amount();
                else if (modifier.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) multiplied[0] += modifier.amount();
            }
        });
        return (float) (added[0] + multiplied[0]);
    }

    /**
     * 投掷伤害的认定名单：只有"实体方块"（有碰撞体积的方块，如石头、门板、原木）
     * 和"工具/武器"（有攻击伤害属性，如剑、斧、镐）砸人才疼。
     * 枯叶堆、牛肉、铁锭、木棍这种既没有碰撞体积又没有攻击力的零碎丢出去不痛不痒，
     * 直接穿过生物、不结算任何伤害。
     */
    public static boolean isDamageCapableThrow(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (cn.blockforge.generated.modc6a83298.entity.FlyingStackEntity.isSolidBlockStack(stack)) return true;
        return itemAttackBonus(stack) > 0.0f;
    }

    /** 反义写法：读起来顺（"这件东西丢了没伤害"）。 */
    public static boolean isHarmlessThrow(ItemStack stack) {
        return !isDamageCapableThrow(stack);
    }

    // ---------------------------------------------------------------- 能力四：抱起/丢出

    private static void grabOrThrow(ServerPlayer player) {
        UUID uuid = player.getUUID();
        GrabState grab = GRABS.get(uuid);
        if (grab != null && !grab.thrown) {
            throwHeld(player, grab);
            return;
        }
        if (grab != null) return; // 正在空中飞行，等落定
        Integer cooling = GRAB_COOLDOWNS.get(uuid);
        if (cooling != null) {
            GeneratedMod.feedback(player, "丢人冷却中：还要 " + Mth.ceil(cooling / 20.0f) + " 秒", false);
            return;
        }
        if (!player.getMainHandItem().isEmpty()) return;
        LivingEntity target = lookTarget(player, 4.5);
        if (target == null) return;
        if (target instanceof Player tp && tp.getAbilities().invulnerable) {
            GeneratedMod.feedback(player, "对方无法被抱起", false);
            return;
        }
        GrabState state = new GrabState(target.getUUID(), player.level().dimension());
        state.targetRef = target;
        state.required = struggleSeconds(player, target) * 20;
        GRABS.put(uuid, state);
        GRAB_COOLDOWNS.put(uuid, GRAB_COOLDOWN);
        target.setNoGravity(true);
        player.playNotifySound(SoundEvents.IRON_GOLEM_ATTACK, SoundSource.PLAYERS, 0.8f, 1.4f);
        GeneratedMod.feedback(player, "已抱起目标，再按释放魔法键丢出去", true);
    }

    private static LivingEntity lookTarget(ServerPlayer player, double reach) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(reach));
        AABB scan = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, start, end, scan,
            entity -> entity instanceof LivingEntity living && living.isAlive() && entity != player
                && !(entity instanceof Player tp && tp.getAbilities().invulnerable)
                && player.hasLineOfSight(entity),
            reach * reach);
        if (hit != null && hit.getEntity() instanceof LivingEntity living) return living;
        return null;
    }

    private static void throwHeld(ServerPlayer player, GrabState grab) {
        grab.thrown = true;
        grab.thrownTicks = 0;
        LivingEntity target = findGrabTarget(player.getServer(), grab);
        if (target == null) {
            releaseTargetNoGravity(grab);
            GRABS.remove(player.getUUID());
            return;
        }
        target.setNoGravity(false);
        Vec3 look = player.getLookAngle();
        double power = 1.35 + (isFull(player) ? 0.55 : 0.0) + (score(player) >= 80 ? 0.15 : 0.0);
        target.setDeltaMovement(look.x * power, look.y * power + 0.45, look.z * power);
        target.hurtMarked = true;
        target.fallDistance = 0;
        grab.lastVel = target.getDeltaMovement();
        player.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.9f);
    }

    private static void tickGrab(ServerPlayer player) {
        UUID uuid = player.getUUID();
        GrabState grab = GRABS.get(uuid);
        if (grab == null) return;
        if (player.getServer() == null) return;
        if (!player.level().dimension().equals(grab.dim)) {
            // 抱起者换维度：立刻把目标放回旧维度，绝不能跨维度远程拖拽
            LivingEntity old = findGrabTarget(player.getServer(), grab);
            if (old != null) {
                old.setNoGravity(false);
                old.setDeltaMovement(Vec3.ZERO);
                old.hurtMarked = true;
            } else {
                releaseTargetNoGravity(grab);
            }
            GRABS.remove(uuid);
            return;
        }
        ServerLevel world = player.getServer().getLevel(grab.dim);
        LivingEntity target = world == null ? null : findGrabTarget(player.getServer(), grab);
        if (target == null || !target.isAlive()) {
            releaseTargetNoGravity(grab);
            GRABS.remove(uuid);
            return;
        }
        if (!target.level().dimension().equals(grab.dim)) {
            // 目标自己换了维度：本次抓取直接结束，不做传送
            target.setNoGravity(false);
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
            GRABS.remove(uuid);
            return;
        }
        if (!grab.thrown) {
            // 举起：把目标悬在身前
            Vec3 look = player.getLookAngle();
            double hx = player.getX() + look.x * 1.1;
            double hz = player.getZ() + look.z * 1.1;
            double hy = player.getY() + 0.6;
            target.teleportTo(hx, hy, hz);
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
            target.fallDistance = 0;
            target.setNoGravity(true);
            grab.elapsed++;

            boolean sneaking = target instanceof Player tp && tp.isShiftKeyDown();
            boolean struggled = target instanceof Player ? (sneaking && !grab.wasSneaking) : true;
            grab.wasSneaking = sneaking;
            if (grab.elapsed >= grab.required && struggled) {
                releaseGrab(player, grab, target);
                return;
            }
            if (target instanceof ServerPlayer sp) {
                if (grab.hintTimer-- <= 0) {
                    grab.hintTimer = 40;
                    int remain = grab.required - grab.elapsed;
                    sp.displayClientMessage(remain > 0
                        ? Component.literal("你被怪力举起来了！" + Mth.ceil(remain / 20.0) + " 秒后按 SHIFT 挣扎")
                        : Component.literal("就是现在，按 SHIFT 挣扎下来！"), true);
                }
            }
            if (player.distanceToSqr(target) > 100.0) releaseGrab(player, grab, target);
        } else {
            Vec3 velocity = target.getDeltaMovement();
            double prevSpeed = grab.lastVel.length();
            double nowSpeed = velocity.length();
            grab.thrownTicks++;
            // 被丢的人不吃原版"摔落伤害"：整个过程每 tick 抹掉坠落距离，落地就是落地
            target.fallDistance = 0.0F;
            boolean crashed = grab.thrownTicks > 1 && prevSpeed > 0.5 && nowSpeed < prevSpeed * 0.55;
            if (crashed) {
                // 区分"撞墙"与"落地"：这次急停丢掉的动量以竖直分量为主（被地面接住）、
                // 或人已经踩在地上，都算正常落地——零伤害。只有还在半空中被横向硬怼停
                // 才算撞墙（用户报的"碰到地板也判定为撞墙造成伤害"就是这个没区分）。
                Vec3 lost = grab.lastVel.subtract(velocity);
                boolean floorLanding = target.onGround()
                    || Math.abs(lost.y) >= Math.hypot(lost.x, lost.z);
                if (!floorLanding) {
                    // 用户要求大幅调低丢人伤害：之前 速度×9+3（一发十几颗心），
                    // 现在 速度×1.2、封顶 2 颗心，轻摔基本等于无伤
                    float damage = Math.min(2.0f, (float) (prevSpeed * 1.2 * damageMult(player)));
                    if (damage >= 0.5f) {
                        target.hurtServer(world, world.damageSources().playerAttack(player), damage);
                        world.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.5), target.getZ(),
                            8, 0.2, 0.3, 0.2, 0.1);
                        GeneratedMod.playPrivateSound(player, SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS,
                            target.getX(), target.getY(), target.getZ(), 0.6f, 0.7f);
                    }
                }
                GRABS.remove(uuid);
                return;
            }
            if (target.onGround() && nowSpeed < 0.08 && grab.thrownTicks > 4) {
                GRABS.remove(uuid);
                return;
            }
            if (grab.thrownTicks > 200) GRABS.remove(uuid);
            grab.lastVel = velocity;
        }
    }

    private static void releaseGrab(ServerPlayer player, GrabState grab, LivingEntity target) {
        target.setNoGravity(false);
        Vec3 side = new Vec3(-player.getLookAngle().z, 0.0, player.getLookAngle().x);
        target.teleportTo(player.getX() + side.x * 1.2, player.getY() + 0.1, player.getZ() + side.z * 1.2);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        GRABS.remove(player.getUUID());
        GeneratedMod.feedback(player, "目标挣脱下来了", false);
    }

    /** 抱起者掉线/换维度时兜底放下目标。 */
    private static void dropHeldEntity(MinecraftServer server, GrabState grab) {
        LivingEntity target = findGrabTarget(server, grab);
        if (target != null) {
            target.setNoGravity(false);
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
        }
    }

    private static LivingEntity findGrabTarget(MinecraftServer server, GrabState grab) {
        ServerLevel world = server.getLevel(grab.dim);
        if (world != null) {
            Entity entity = world.getEntity(grab.targetId);
            if (entity instanceof LivingEntity living && living.isAlive()) return living;
        }
        // 玩家即使已经换维度，也先从在线列表里找出来，交给 tickGrab 做安全收尾
        ServerPlayer online = server.getPlayerList().getPlayer(grab.targetId);
        if (online != null && online.isAlive()) return online;
        LivingEntity ref = grab.targetRef;
        return ref != null && ref.isAlive() && !ref.isRemoved() ? ref : null;
    }

    private static void releaseTargetNoGravity(GrabState grab) {
        LivingEntity ref = grab.targetRef;
        if (ref != null) {
            ref.setNoGravity(false);
            ref.setDeltaMovement(Vec3.ZERO);
            ref.hurtMarked = true;
        }
    }

    // ---------------------------------------------------------------- 选中/同步

    private static int selected(Player player) {
        int stored = GeneratedMod.score(player, SELECTED_OBJECTIVE);
        if (stored >= 1 && stored <= 4) return stored;
        return SELECTED_MEMORY.getOrDefault(player.getUUID(), 1);
    }

    private static void setSelected(ServerPlayer player, int ability) {
        GeneratedMod.setScore(player, SELECTED_OBJECTIVE, ability);
        SELECTED_MEMORY.put(player.getUUID(), ability);
        player.getTags().removeIf(tag -> tag.startsWith(POWER_SELECTED + ":"));
    }

    private static int activeMask(Player player) {
        return player.getTags().contains(POWER_ACTIVE + ":1") ? 1 << 1 : 0;
    }

    private static int unlockedMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= 4; ability++) {
            if (isUnlocked(player, ability)) mask |= 1 << ability;
        }
        return mask;
    }

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 Power 标签；2 = 被沉默；3 = 旁观者（旁观最优先，全模组同一约定）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(POWER_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    /** 丢人冷却剩余秒数（向上取整）：同步给客户端显示。 */
    private static int grabCooldownSeconds(Player player) {
        Integer ticks = GRAB_COOLDOWNS.get(player.getUUID());
        return ticks == null || ticks <= 0 ? 0 : (int) Math.ceil(ticks / 20.0);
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
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
            new PowerStatePayload(selected(player), activeMask(player), canUse(player), blockReason(player),
                unlockedMask(player), grabCooldownSeconds(player)));
    }

    private static String stateKey(Player player) {
        return selected(player) + ":" + activeMask(player) + ":" + canUse(player) + ":" + blockReason(player)
            + ":" + unlockedMask(player) + ":" + grabCooldownSeconds(player);
    }

    private static String abilityName(int ability) {
        return switch (ability) {
            case 1 -> "怪力";
            case 2 -> "破门而入！";
            case 3 -> "投掷";
            case 4 -> "丟人";
            default -> "未知技能";
        };
    }

    private static String usageHint(int ability) {
        return switch (ability) {
            case 2 -> "空手准星对着门/活板门，按释放魔法键";
            case 3 -> "主手拿着想丢的东西，按住释放魔法键蓄力，松手投出";
            case 4 -> "空手点按释放魔法键";
            default -> "点按释放魔法键开关";
        };
    }

    // ---------------------------------------------------------------- 状态结构

    private static final class GrabState {
        final UUID targetId;
        final net.minecraft.resources.ResourceKey<Level> dim;
        boolean thrown;
        int elapsed;
        int required;
        boolean wasSneaking;
        int hintTimer = 10;
        int thrownTicks;
        Vec3 lastVel = Vec3.ZERO;
        /** 抓取时的目标引用：实体暂时不在当前世界/区块时用于安全清理 NoGravity。 */
        LivingEntity targetRef;

        GrabState(UUID targetId, net.minecraft.resources.ResourceKey<Level> dim) {
            this.targetId = targetId;
            this.dim = dim;
        }
    }

    private static final class QuickMine {
        final BlockPos pos;
        /** 这次破拆需要几 tick（起手时定死，固定时长，不受急迫/疲劳影响）。 */
        final int required;
        int progress;
        /** 已经发给客户端的裂纹档位（-2=从没发过，-1=已清除，0..9=进行中）。 */
        int lastStage = -2;
        /** 客户端短暂中断（松手一瞬/准星飘走）：暂停计时，宽限期内回来原地续挖。 */
        boolean paused;
        int pauseTicks;

        QuickMine(BlockPos pos, int required) {
            this.pos = pos;
            this.required = required;
        }
    }
}
