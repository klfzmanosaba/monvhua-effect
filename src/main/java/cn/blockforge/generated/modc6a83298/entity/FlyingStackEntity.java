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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 破门而入 / 投掷 共用的弹射物基类：像箭一样飞，不再是掉落物。
 *
 * 物理是自己逐 tick 写的（服务端权威、客户端纯弹道跟飞），刻意绕开原版
 * ThrownEntity.tick 里"命中即吸附到命中点"的做法——门在门口、门框、
 * 脚边这种狭窄空间生成时，原版射线会在第 1~2 tick 就撞上地面或门框，
 * 看上去就像"只破坏了、没飞出去"。现在：
 * 1) 生成后的"免方块碰撞"豁免期（startupTicks()）只留给破门（门在门框里出生）；
 *    投掷物从眼前出生，第一 tick 起就做方块判定，不再穿墙（用户报的 bug）；
 * 2) 判定箱不再是统一的小豆丁：跟着携带物品走——门 0.95×1.9（两格高）、
 *    方块 0.9×0.9（一格正方体）、工具 0.8×0.9（一格高），并且垂直方向以实体
 *    坐标为中心上下各一半（渲染也是画在中心），外观扫过谁就砸得中谁；
 * 3) 撞到生物：只有"实体方块或带攻击力的工具"才结算伤害（投牛肉、铁锭这种
 *    零碎直接穿过去，不痛）；撞完卸力坠落；
 * 4) 撞上方块分两种物理：
 *    · 实体方块（有碰撞体积的 BlockItem，含门板）→ 撞墙只软弹一下，
 *      落地几乎不弹、沿地面蹭两步就停（模拟摩擦），不会 Q 弹连跳；
 *    · 工具等其余物品 → 撞到哪钉到哪（类似插地的箭），走近自动拾取，超时消失；
 * 5) 停住时把命中面法线记进数据流，渲染器据此让门/物品"贴面平躺"。
 *
 * 方块碰撞射线只探"本 tick 真实要走的那一小段"（pos → pos+vel），
 * 不再用原版 getCollision 那条 5 格长的预探射线——那会让门离墙还远就隔空反弹。
 */
public abstract class FlyingStackEntity extends ThrowableItemProjectile {
    /** 飞行段的前几 tick 不做任何方块碰撞判定（只给"破门而入"用：门在门框里出生，需要豁免期飞出）。 */
    private static final int STARTUP_TICKS = 4;
    /** 每 tick 的速度衰减，略沉于雪球，像门板这种大件。 */
    private static final double DRAG = 0.98;

    /** 撞墙反弹：法向保留的动能比例——软弹一下，不是乒乓球。 */
    private static final double WALL_RESTITUTION = 0.28;
    /** 撞墙时沿墙面下滑/擦行的速度保留比例。 */
    private static final double WALL_TANGENT = 0.6;
    /** 落地（撞地面）反弹：门板拍地只弹得起一点点。 */
    private static final double FLOOR_RESTITUTION = 0.12;
    /** 落地摩擦：沿地面蹭两步就停，很快平放。 */
    private static final double FLOOR_TANGENT = 0.5;
    /** 反弹后速度低于这个值就不再弹，就地停稳平放。 */
    private static final double BOUNCE_MIN_SPEED = 0.3;
    /** 弹性方块最多弹几下（含撞墙），之后直接停。 */
    private static final int MAX_BOUNCES = 2;

    /** 钉在地上的状态同步给客户端，客户端据此停掉飞行物理与自转。 */
    private static final EntityDataAccessor<Boolean> LANDED =
        SynchedEntityData.defineId(FlyingStackEntity.class, EntityDataSerializers.BOOLEAN);
    /** 落地时贴的方块面（Direction 序数），客户端据此摆正"平躺"姿态。 */
    private static final EntityDataAccessor<Byte> LAND_SIDE =
        SynchedEntityData.defineId(FlyingStackEntity.class, EntityDataSerializers.BYTE);

    /** 撞人伤害 = 速度 × 2 × damageMult + itemBaseDamage（弓箭式公式）。 */
    private double damageMult = 1.0;
    private float itemBaseDamage = 0.0f;
    /** 只有实体方块与有攻击力的工具才结算伤害；牛肉、铁锭这种丢出去不痛。 */
    private boolean damageCapable = true;
    /** true = 实体方块物理（弹跳滚动）；false = 工具物理（撞到哪钉到哪）。 */
    private boolean bounceMode;
    /** 是否已经撞过生物（一次飞行只结算一次伤害）。 */
    private boolean struck;
    private int bounceCount;
    private int flightTicks;
    private int landedTicks;
    /** 飞多久强制落地（防止穿到奇怪的地方），到时后钉在地上的存续时限。 */
    private int flightLimit = 600;
    private int landedLimit = 1200;
    /** 客户端记录的"钉住那一刻的 age"，用于冻结翻滚角度。 */
    private int clientFrozenAge;
    /** 上一次真正应用到实体身上的判定箱尺寸，变了才重算（每 tick 轻量比对）。 */
    private EntityDimensions appliedDims;

    protected FlyingStackEntity(EntityType<? extends FlyingStackEntity> type, Level world) {
        super(type, world);
    }

    protected FlyingStackEntity(EntityType<? extends FlyingStackEntity> type, Level world,
                                double x, double y, double z, ItemStack stack) {
        super(type, x, y, z, world, stack);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LANDED, false);
        builder.define(LAND_SIDE, (byte) 1); // 1 = UP
    }

    /** 携带物品由构造器/setStack 决定，这里只是原版接口的兜底。 */
    @Override
    protected Item getDefaultItem() {
        return Items.AIR;
    }

    /**
     * "实体方块"判定：是方块、且有真实碰撞体积（枯叶堆/花草/头颅这种没有碰撞的不算）。
     * 实体方块既能砸疼人，也走弹性物理。
     */
    public static boolean isSolidBlockStack(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
        BlockState state = blockItem.getBlock().defaultBlockState();
        return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /**
     * 判定箱跟外观走（原版判定箱底面是正方形，做不出真"扁平"，取翻滚姿态的
     * 外接近似）：门 = 两格高、方块 = 一格正方体、工具/杂物 = 一格高。
     */
    public static EntityDimensions dimensionsForStack(ItemStack stack) {
        if (stack.isEmpty()) return EntityDimensions.fixed(0.4f, 0.4f);
        if (stack.getItem() instanceof BlockItem blockItem) {
            if (blockItem.getBlock() instanceof DoorBlock) {
                return EntityDimensions.fixed(0.95f, 1.9f); // 整扇门：两格高
            }
            if (blockItem.getBlock() instanceof TrapDoorBlock) {
                return EntityDimensions.fixed(0.9f, 0.45f); // 活板门：扁平一片
            }
            if (isSolidBlockStack(stack)) {
                return EntityDimensions.fixed(0.9f, 0.9f); // 实体方块：一格正方体
            }
            return EntityDimensions.fixed(0.5f, 0.5f); // 花草枯叶堆这种没体积的零碎
        }
        return EntityDimensions.fixed(0.8f, 0.9f); // 剑、工具等：手持大小、一格高
    }

    /** 覆盖原版的"按实体类型给尺寸"：同一类型的实体也能各拿各的判定箱。 */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return dimensionsForStack(getItem());
    }

    /**
     * 原版判定箱是从实体坐标往"上"长的，而渲染把门/方块/工具画在坐标"正中"
     * （翻滚也绕中心）。这里把判定箱改成以坐标为中心上下各一半，
     * 外观扫到谁，判定就扫到谁。
     */
    @Override
    protected AABB makeBoundingBox(Vec3 pos) {
        EntityDimensions dims = getDimensions(getPose());
        double halfW = dims.width() / 2.0;
        double halfH = dims.height() / 2.0;
        return new AABB(pos.x - halfW, pos.y - halfH, pos.z - halfW,
            pos.x + halfW, pos.y + halfH, pos.z + halfW);
    }

    public void configureThrow(LivingEntity cause, double damageMult, float itemBaseDamage,
                               int landedLimitTicks, boolean damageCapable) {
        setOwner(cause);
        this.damageMult = damageMult;
        this.itemBaseDamage = itemBaseDamage;
        this.landedLimit = landedLimitTicks;
        this.damageCapable = damageCapable;
        this.bounceMode = isSolidBlockStack(getItem());
    }

    /**
     * 出生后的"免方块碰撞"豁免 tick 数。只有破门需要（门在门框/门板位置出生，
     * 不豁免就会第 1 tick 判到自己那格门框上）；投掷物从玩家眼前 0.7 格出生，
     * 本来就在空气里，豁免期是多余的——之前正是这 4 tick × 最高 3 格/tick 的
     * 无判定窗口让投掷物整段穿过墙飞出去（用户报的"穿墙"）。子类按需收紧。
     */
    protected int startupTicks() {
        return STARTUP_TICKS;
    }

    public boolean isDamageCapable() {
        return damageCapable;
    }

    public boolean isLanded() {
        return this.entityData.get(LANDED);
    }

    /** 落地贴的面（Direction 序数，0..5）。 */
    public int getLandSide() {
        return this.entityData.get(LAND_SIDE);
    }

    /** 渲染用：已钉住时返回冻结的 age（客户端），否则返回当前 age。 */
    public int spinAge() {
        return isLanded() ? clientFrozenAge : this.tickCount;
    }

    @Override
    public void tick() {
        this.baseTick(); // 保留原版的 fire/void 记账，渲染插值依赖它
        // 注意：Entity.baseTick 并不自增 age（那是 LivingEntity 的活），之前"东西飞出去
        // 不旋转"的根源就是翻滚角一直拿这个从没涨过的 age 在算。两端各自 +1，
        // 渲染的自转才有得转。
        this.tickCount++;
        // 判定箱跟着携带物品走（门两格高、方块一格、工具一格高），两端各自同步；
        // 只在尺寸真的变了才重算，一次 equals 比对而已，不贵。
        EntityDimensions wantDims = dimensionsForStack(getItem());
        if (!wantDims.equals(appliedDims)) {
            appliedDims = wantDims;
            refreshDimensions();
        }
        if (isLanded()) {
            if (!level().isClientSide) {
                tickLanded((ServerLevel) level());
            }
            return;
        }
        boolean server = !level().isClientSide;
        if (server) {
            flightTicks++;
            if (flightTicks > flightLimit) {
                land(position(), null);
                return;
            }
        }
        // 自写弹道：重力 + 阻力 + 逐 tick 推进；服务端额外做射线判定
        Vec3 vel = getDeltaMovement().add(0.0, -getDefaultGravity(), 0.0).scale(DRAG);
        Vec3 target = position().add(vel);

        if (server) {
            Vec3 from = position();
            // 方块判定：只探本 tick 真实要走的那一小段。原版 getCollision 也是
            // pos → pos+velocity，不是 5 格预探；之前 Q 弹主要来自参数过弹。
            BlockHitResult blockHit = null;
            if (flightTicks > startupTicks()) {
                blockHit = level().clip(new ClipContext(from, target,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                if (blockHit != null && blockHit.getType() == HitResult.Type.MISS) {
                    blockHit = null;
                }
            }
            // 生物判定：如果这一小段会先撞方块，就只扫到方块前，不能穿墙打人。
            Vec3 entityEnd = blockHit != null ? blockHit.getLocation() : target;
            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level(), this, from, entityEnd,
                getBoundingBox().expandTowards(vel).inflate(0.15), this::canHitEntity,
                ProjectileUtil.computeMargin(this));

            if (blockHit != null) {
                if (bounceMode) {
                    // 实体方块：撞墙软弹一下、落地几乎不弹蹭两步就停（tryBounce 里结算）
                    tryBounce(blockHit, vel);
                    return; // 弹开或停稳：本 tick 的位置/速度由 tryBounce/land 写好
                }
                land(blockHit.getLocation(), blockHit);
                return;
            }
            if (entityHit != null) {
                if (entityHit.getEntity() instanceof LivingEntity victim
                    && !struck && victim.isAlive() && damageCapable) {
                    struck = true;
                    double speed = vel.length();
                    float damage = Math.max(1.0f, (float) (speed * 2.0 * damageMult) + itemBaseDamage);
                    LivingEntity cause = getOwner() instanceof LivingEntity living ? living : null;
                    victim.hurtServer((ServerLevel) level(),
                        cause != null ? level().damageSources().thrown(cause, this) : level().damageSources().generic(),
                        damage);
                    victim.setDeltaMovement(victim.getDeltaMovement().add(0.0, 0.25, 0.0));
                    victim.hurtMarked = true;
                    ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT,
                        victim.getX(), victim.getY(0.5), victim.getZ(), 12, 0.3, 0.4, 0.3, 0.12);
                    // 撞完卸掉大部分动能，歪歪斜斜坠到就近地面
                    vel = vel.scale(0.22).add(0.0, -0.08, 0.0);
                    target = entityHit.getLocation();
                }
            }
        }

        setPos(target);
        setDeltaMovement(vel);
        updateRotation(); // 朝向跟着速度走（yaw/pitch），渲染与原版弹体同步
        if (server) hurtMarked = true;
    }

    /**
     * 实体方块撞上方块：撞墙软弹一下（顺带沿墙下滑），撞地面几乎不弹——
     * 法向速度打掉近九成、切向按摩擦衰减，蹭两步就停，然后渲染器让它平躺。
     * 位置/速度在这里写好，本 tick 不再走通用的推进收尾。
     */
    private void tryBounce(BlockHitResult hit, Vec3 vel) {
        Direction side = hit.getDirection();
        boolean floor = side == Direction.UP;
        Vec3 normal = Vec3.atLowerCornerOf(side.getUnitVec3i());
        double closing = -vel.dot(normal); // 撞向表面的速度分量
        if (closing <= 0.02) {
            // 几乎平行擦过：不吃碰撞，照常飞完这一 tick 的位移
            setPos(position().add(vel));
            setDeltaMovement(vel);
            hurtMarked = true;
            updateRotation();
            return;
        }
        double restitution = floor ? FLOOR_RESTITUTION : WALL_RESTITUTION;
        double tangent = floor ? FLOOR_TANGENT : WALL_TANGENT;
        Vec3 normalPart = normal.scale(vel.dot(normal));
        Vec3 tangentPart = vel.subtract(normalPart);
        Vec3 reflected = normalPart.scale(-restitution).add(tangentPart.scale(tangent));
        bounceCount++;
        Vec3 settlePos = hit.getLocation().add(normal.scale(0.02));
        double speed = reflected.length();
        // 弹不动了（或已经弹过一轮）就就地停稳，贴面平放
        if (bounceCount > MAX_BOUNCES || speed < BOUNCE_MIN_SPEED) {
            land(hit.getLocation(), hit);
            return;
        }
        // 撞击闷响（按撞击力度缩音量）
        Level world = level();
        if (closing > 0.12) {
            playOwnerSoundOnly(world, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS,
                settlePos.x, settlePos.y, settlePos.z,
                Math.min(0.6f, (float) closing * 0.45f), 0.65f + (float) (bounceCount % 3) * 0.08f);
        }
        teleportTo(settlePos.x, settlePos.y, settlePos.z);
        setDeltaMovement(reflected);
        hurtMarked = true;
        updateRotation();
    }

    /**
     * 砸地闷响只给"扔它的人"听：服务端单独给主人发一条音效包；
     * 客户端本地预测路径一律不出声（别人看你扔的时候，他们那边不会再"咔哒"）。
     */
    private void playOwnerSoundOnly(Level world, SoundEvent sound, SoundSource category,
                                    double x, double y, double z, float volume, float pitch) {
        if (world.isClientSide || !(world instanceof ServerLevel serverWorld)) return;
        Entity owner = getOwner();
        if (owner != null) GeneratedMod.playPrivateSound(serverWorld.getServer(), owner.getUUID(),
            sound, category, x, y, z, volume, pitch);
    }

    /** 撞上方块/超时：沿命中面法线让开一点，停住并"钉"在地上。 */
    private void land(Vec3 hitPos, BlockHitResult blockHit) {
        Vec3 settle = hitPos;
        int side = 1; // UP
        if (blockHit != null) {
            side = blockHit.getDirection().ordinal();
            Vec3 normal = Vec3.atLowerCornerOf(blockHit.getDirection().getUnitVec3i());
            settle = hitPos.add(normal.scale(0.3));
        }
        teleportTo(settle.x, settle.y, settle.z);
        setDeltaMovement(Vec3.ZERO);
        hurtMarked = false; // 之后由原版同步真实落点，客户端插值钉到位
        this.entityData.set(LAND_SIDE, (byte) side);
        this.entityData.set(LANDED, true);
        this.clientFrozenAge = this.tickCount; // 客户端本地也会跑到这里（超时/钉地），先记一份
        landedTicks = 0;
        Level world = level();
        playOwnerSoundOnly(world, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS,
            settle.x, settle.y, settle.z, 0.55f, 0.7f);
    }

    private void tickLanded(ServerLevel world) {
        landedTicks++;
        if (landedTicks > landedLimit) {
            discard();
            return;
        }
        if (landedTicks < 20) return; // 刚钉下的一瞬不立刻被扔它的人吸走
        AABB reach = getBoundingBox().inflate(0.9);
        for (Player player : world.getEntitiesOfClass(Player.class, reach,
            p -> p.isAlive() && !p.isSpectator())) {
            ItemStack stack = getItem();
            if (stack.isEmpty()) break;
            if (player.getInventory().add(stack.copy())) {
                if (player instanceof ServerPlayer pickupBy) GeneratedMod.playPrivateSound(pickupBy,
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, getX(), getY(), getZ(), 0.4f, 1.15f);
                discard();
                return;
            }
        }
    }

    /** 客户端收到 LANDED=是 的那一帧，把翻滚角度冻结在"此刻"，落地姿态自然定格。 */
    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (data == LANDED && isLanded() && level().isClientSide && clientFrozenAge == 0) {
            clientFrozenAge = this.tickCount;
        }
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    /** 飞行轨迹比雪球略沉一点，更像门板这种大件。 */
    @Override
    protected double getDefaultGravity() {
        return 0.04;
    }
}
