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

package cn.blockforge.generated.modc6a83298.entity;

import cn.blockforge.generated.modc6a83298.GeneratedMod;
import cn.blockforge.generated.modc6a83298.NoEntrySystem;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 茈（管理员魔法一）：实体化的黑洞球。
 * 外观由客户端绘制（蓄力双球融合 + 屏幕空间紫色黑洞与真实背景引力透镜），服务端只管玩法。
 *
 * 不卡顿的关键（上一版"移动、发射、碎方块都卡卡的"的根源都在这）：
 * 1) 蓄力预览段服务端每 tick requestTeleport 拖着一颗球跟着准星跑——每传一次
 *    客户端就要硬拉一次位置，20 次/秒的"瞬移"看起来就是一抽一抽的。
 *    现在蓄力段实体位置完全不动，渲染器在客户端按"主人的眼睛+视线"每帧
 *    （60+ FPS，插值后）自己算锚点，球是"焊"在你的准星上的，绝对顺滑；
 * 2) 发射后服务端不再 requestTeleport，而是逐 tick setPosition 匀速推进
 *    （原版弹体的走法）：速度包同步一次后，客户端与服务端各自积分出同样的
 *    直线，位置纠正只当微调，不再是每 tick 一次硬瞬移；
 * 3) 沿途碎块只扫"本轮新进入的范围"，不重复处理刚炸过的方块，也跳过基岩。
 *
 * 尺寸曲线（本次改动）：融合完成后球保持半径 1 格，发射后在前 5 格行程内
 * 匀速膨胀到半径 3 格，之后以最大半径一路推平到底。
 * 碎块扫掠（本次修复"留下不少残余"）：旧版用"整数格偏移距离"判定球是否盖住
 * 一个方块，等效球心偏了最多 0.87 格，加上跳过判据用的却是方块中心真实距离，
 * 两把尺子对不上——被"跳过"的那层壳根本没被炸过，于是隧道壁上残留一圈打不动
 * 的方块。现在统一改成"球与方块 AABB 最近点"判定，跳过判据也收紧到上一轮
 * 半径减 0.9 格以内（保证被跳过的确实处理过），残余问题从根上消除。
 */
public class BlackHoleOrbEntity extends Entity {
    /** 飞行多久后自爆（与原粒子版一致：70 tick = 3.5 秒）。 */
    public static final int MAX_FLIGHT_TICKS = 70;
    /** 刚发射时的半径：与蓄力融合完成后的预览球一致（1 格）。 */
    public static final float START_RADIUS = 1.0f;
    /** 完全膨胀后的最大半径（3 格）。 */
    public static final float MAX_RADIUS = 3.0f;
    /** 膨胀行程：发射后前 5 格内从 START_RADIUS 涨到 MAX_RADIUS。 */
    public static final double EXPAND_DISTANCE = 5.0;

    private static final EntityDataAccessor<Float> RADIUS =
        SynchedEntityData.defineId(BlackHoleOrbEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CHARGING =
        SynchedEntityData.defineId(BlackHoleOrbEntity.class, EntityDataSerializers.BOOLEAN);
    /** 蓄力进度 0..1（蓝红双球融合 → 黑洞随蓄力变大，客户端据此演动画）。 */
    private static final EntityDataAccessor<Float> CHARGE_PROGRESS =
        SynchedEntityData.defineId(BlackHoleOrbEntity.class, EntityDataSerializers.FLOAT);
    /** 蓄力主人的实体 id（不是 UUID）：客户端每帧拿主人当前的眼睛位置+朝向定位预览球。 */
    private static final EntityDataAccessor<Integer> OWNER_ID =
        SynchedEntityData.defineId(BlackHoleOrbEntity.class, EntityDataSerializers.INT);

    /** 蓄力者（也是伤害归属者），仅服务端使用。 */
    private UUID ownerUuid;
    private float damage;
    private int tickCount;
    /** 发射后累计行程（格）：决定膨胀进度。 */
    private double traveled;
    /** 上一 tick 的碎块扫掠中心与当时的半径：本轮据此跳过确实处理过的内核。 */
    private Vec3 lastSwept;
    private float lastSweptRadius;
    /** 本轮已结算过伤害的目标，防止一格碰多次。 */
    private final Set<UUID> hit = new HashSet<>();

    public BlackHoleOrbEntity(EntityType<? extends BlackHoleOrbEntity> type, Level world) {
        super(type, world);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // 1.21.8 的 Entity.initDataTracker 是抽象方法，没有父类实现可调
        builder.define(RADIUS, 0.4f);
        builder.define(CHARGING, true);
        builder.define(CHARGE_PROGRESS, 0.0f);
        builder.define(OWNER_ID, -1);
    }

    /** 纯瞬态能量球（shouldSave=false），本来就不会进存档，无需写自定义数据。 */
    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput view) {
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput view) {
    }

    /** 能量球无视一切伤害（1.21.8 抽象方法）：打不破，只能等它自己引爆或撞停。 */
    @Override
    public boolean hurtServer(ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    // ---------------------------------------------------------------- 状态读写

    public float getOrbRadius() {
        return this.entityData.get(RADIUS);
    }

    /** 半径同步给所有客户端（渲染器据此画球），同时撑大碰撞箱免被视锥裁掉。 */
    public void setOrbRadius(float radius) {
        this.entityData.set(RADIUS, radius);
        refreshBoundingBox();
    }

    public boolean isCharging() {
        return this.entityData.get(CHARGING);
    }

    /** 蓄力进度 0..1：渲染器据此演"蓝红双球靠近 → 融合 → 黑洞增大"。 */
    public float getChargeProgress() {
        return this.entityData.get(CHARGE_PROGRESS);
    }

    public void setChargeProgress(float progress) {
        this.entityData.set(CHARGE_PROGRESS, progress);
    }

    public int getOwnerEntityId() {
        return this.entityData.get(OWNER_ID);
    }

    // ---------------------------------------------------------------- 生命周期

    /** 开始蓄力预览：绑定主人。此后服务端不再移动这颗球，位置由客户端按主人准星算。 */
    public void beginCharge(ServerPlayer owner) {
        this.ownerUuid = owner.getUUID();
        this.tickCount = 0;
        this.traveled = 0;
        this.lastSwept = null;
        this.lastSweptRadius = 0;
        this.entityData.set(CHARGING, true);
        this.entityData.set(CHARGE_PROGRESS, 0.0f);
        this.entityData.set(OWNER_ID, owner.getId());
    }

    /** 松手发射：退出预览模式，给出速度与威力参数。位置一次性摆到准星锚点后起飞。 */
    public void launch(Vec3 velocity, float radius, float damage, UUID owner) {
        this.ownerUuid = owner;
        this.damage = damage;
        this.tickCount = 0;
        this.traveled = 0;
        this.lastSwept = null;
        this.lastSweptRadius = 0;
        this.hit.clear();
        this.entityData.set(CHARGING, false);
        setOrbRadius(radius);
        setDeltaMovement(velocity);
        hurtMarked = true;
    }

    @Override
    public void tick() {
        super.tick();
        this.tickCount++;
        if (level().isClientSide) {
            // 客户端什么都不用做：原版移动插值管线会平滑服务端每 tick 推来的位置；
            // 蓄力段实体根本不动，球由渲染器按主人准星每帧锚定（见 BlackHoleOrbRenderer）。
            return;
        }
        if (!(level() instanceof ServerLevel world)) {
            return;
        }
        if (isCharging()) {
            // 预览态：主人掉线/换维度就自毁；位置、大小动画全是客户端的事，服务端零发包。
            ServerPlayer owner = ownerUuid == null ? null
                : world.getServer().getPlayerList().getPlayer(ownerUuid);
            // 旧版本只检查主人是否在线：主人换维度后旧预览球留在旧维度且永不销毁。
            // 必须同时核对主人仍在同一世界，否则连续跨维度蓄力会累积泄漏实体。
            if (tickCount > 5 && (owner == null || owner.level() != world)) {
                discard();
            }
            return;
        }
        if (tickCount > MAX_FLIGHT_TICKS) {
            burst(world);
            return;
        }
        Vec3 next = position().add(getDeltaMovement());
        BlockPos ahead = BlockPos.containing(next);
        BlockState aheadState = world.getBlockState(ahead);
        // 基岩/末地传送门框这类不可破坏方块会拦住球
        if (!aheadState.isAir() && aheadState.getDestroySpeed(world, ahead) < 0) {
            burst(world);
            return;
        }
        // 服务端逐 tick 推进（不再 requestTeleport）：客户端持有同一速度自行积分，
        // 服务端位置更新只做缓慢校正，观感从"一顿一顿"变成"一支飞出去的箭"。
        setPos(next);
        // 膨胀：发射后前 5 格行程内，半径从 1 格匀速涨到 3 格，之后维持最大半径。
        Vec3 vel = getDeltaMovement();
        traveled += vel.length();
        if (getOrbRadius() < MAX_RADIUS) {
            float grown = (float) Mth.clamp(
                START_RADIUS + (MAX_RADIUS - START_RADIUS) * Math.min(1.0, traveled / EXPAND_DISTANCE),
                START_RADIUS, MAX_RADIUS);
            if (grown > getOrbRadius()) {
                setOrbRadius(grown);
            }
        }
        sweepBlocks(world, next);
        splashEntities(world, next);
        refreshBoundingBox();
    }

    // ---------------------------------------------------------------- 飞行结算

    /**
     * 沿途清除：球面碰到（与方块 AABB 相交）的所有可破坏方块。
     * 只处理"上一 tick 确实处理不到的新区域"：跳过判据收紧到"方块中心距上一轮
     * 球心 ≤ 上一轮半径 − 0.9 格"——0.9 覆盖球心到方块最近点与到方块中心的
     * 最大误差（半格对角线 ≈ 0.87），保证被跳过的方块上一轮真的被判定过
     * （要么已碎、要么打不动），不会再出现"被跳过但其实没炸"的残余壳。
     */
    private void sweepBlocks(ServerLevel world, Vec3 center) {
        double r = getOrbRadius();
        int ri = (int) Math.ceil(r);
        int px = Mth.floor(center.x);
        int py = Mth.floor(center.y);
        int pz = Mth.floor(center.z);
        double r2 = r * r;
        double skipR = lastSwept == null ? -1.0 : lastSweptRadius - 0.9;
        double skipR2 = skipR > 0 ? skipR * skipR : -1.0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        // 禁行方块管制：主人带 player 标签时，黑洞吞不进禁区里的任何一格——
        // 球照常飞过，只是禁区边界内的方块原样保留（静默跳过，逐格弹提示会刷屏）。
        ServerPlayer sweepOwner = ownerUuid == null
            ? null : world.getServer().getPlayerList().getPlayer(ownerUuid);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ri; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    cursor.set(px + dx, py + dy, pz + dz);
                    if (skipR2 > 0) {
                        double ox = cursor.getX() + 0.5 - lastSwept.x;
                        double oy = cursor.getY() + 0.5 - lastSwept.y;
                        double oz = cursor.getZ() + 0.5 - lastSwept.z;
                        // 上一轮球心距它足够近，必然已被判定过，跳过
                        if (ox * ox + oy * oy + oz * oz <= skipR2) continue;
                    }
                    // 球与方块 AABB 的最近点距离：碰到一格就碎一格（旧版按整数格
                    // 偏移量测距，等效球心偏移最多 0.87 格，是残余的真正来源）
                    double nx = Mth.clamp(center.x, cursor.getX(), cursor.getX() + 1.0);
                    double ny = Mth.clamp(center.y, cursor.getY(), cursor.getY() + 1.0);
                    double nz = Mth.clamp(center.z, cursor.getZ(), cursor.getZ() + 1.0);
                    double gx = center.x - nx;
                    double gy = center.y - ny;
                    double gz = center.z - nz;
                    if (gx * gx + gy * gy + gz * gz > r2) continue;
                    BlockState state = world.getBlockState(cursor);
                    if (state.isAir()) continue;
                    if (state.getDestroySpeed(world, cursor) < 0) continue;
                    if (NoEntrySystem.magicSweepsPast(world, sweepOwner, cursor)) continue;
                    world.destroyBlock(cursor.immutable(), false);
                }
            }
        }
        lastSwept = center;
        lastSweptRadius = (float) r;
    }

    /** 波及生物：每个目标只结算一次，命中就沿着球的方向甩出去。 */
    private void splashEntities(ServerLevel world, Vec3 center) {
        double r = getOrbRadius();
        AABB box = new AABB(center.x - r, center.y - r, center.z - r, center.x + r, center.y + r, center.z + r);
        ServerPlayer owner = ownerUuid == null ? null : world.getServer().getPlayerList().getPlayer(ownerUuid);
        for (LivingEntity entity : world.getEntitiesOfClass(LivingEntity.class, box,
            e -> e.isAlive() && !hit.contains(e.getUUID()) && !e.getUUID().equals(ownerUuid))) {
            if (entity.distanceToSqr(center) > r * r) continue;
            hit.add(entity.getUUID());
            entity.hurtServer(world, owner != null ? world.damageSources().playerAttack(owner)
                : world.damageSources().magic(), damage);
            entity.setDeltaMovement(getDeltaMovement().scale(2.2));
            entity.hurtMarked = true;
            world.sendParticles(ParticleTypes.WITCH, entity.getX(), entity.getY(0.5), entity.getZ(),
                14, 0.3, 0.4, 0.3, 0.05);
        }
    }

    /** 引爆：黑洞坍缩成一团能量（爆炸闪光用粒子没问题，"球是粒子做的"才是这次要修的）。 */
    private void burst(ServerLevel world) {
        // 引爆前把当前位置整球再扫一遍：撞停/到点自爆那一 tick 球前方的半球
        // 还没推进扫掠，不补这一刀会在隧道尽头留一个半球形的残壳。
        sweepBlocks(world, position());
        Vec3 p = position();
        double r = getOrbRadius();
        world.sendParticles(ParticleTypes.DRAGON_BREATH, p.x, p.y, p.z,
            (int) (30 + r * 20), r, r, r, 0.06);
        world.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z,
            (int) (14 + r * 6), r * 0.7, r * 0.7, r * 0.7, 0.08);
        world.sendParticles(ParticleTypes.PORTAL, p.x, p.y, p.z, 40, r, r, r, 0.1);
        GeneratedMod.playPrivateSound(world.getServer(), ownerUuid, SoundEvents.AMETHYST_BLOCK_RESONATE,
            SoundSource.WEATHER, p.x, p.y, p.z, 1.4f, 0.8f);
        discard();
    }

    private void refreshBoundingBox() {
        float r = getOrbRadius() * 2.4f + 0.2f;
        Vec3 p = position();
        setBoundingBox(new AABB(p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r));
    }

    // ---------------------------------------------------------------- 杂项行为

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        // 不能被弓箭、近战瞄到，它就是颗能量球
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        // 纯瞬态的能量球，不该躺在存档里
        return false;
    }
}
