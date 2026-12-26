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

import cn.blockforge.generated.modc6a83298.ForensicsBridge;
import cn.blockforge.generated.modc6a83298.GeneratedMod;
import cn.blockforge.generated.modc6a83298.LiquidControlSystem;
import cn.blockforge.generated.modc6a83298.MoistBridge;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 「液体操控」能力二"浸染"丢出去的球：水球 / 血球共用一个实体类型，
 * 用数据流里的 KIND 区分（贴图、粒子颜色、施加的效果都跟着它走）。
 *
 * 弹道是喷溅药水的走法：出手带重力、逐 tick 射线判定（服务端权威，
 * 客户端本地积分出同样的弧，观感顺滑）。碰到生物或方块就在命中点"炸开"：
 *  · 水球：原版喷溅药水那套水花粒子 + 范围内所有生物挂 30 秒「潮湿 I」
 *    （paoku 联动，模组不在场就只剩粒子，不报错）；
 *  · 血球：血红色的喷溅粒子 + 范围内所有生物挂 30 秒「染血」
 *    （和潮湿一样是类喷溅药水 AOE，砸在方块上照样范围内都挂）
 *    + 在落点附近投出血迹（monvhua forensics 联动，不在场就只有效果没有血迹）。
 * 纯瞬态弹体，不进存档。
 */
public class LiquidOrbEntity extends ThrowableItemProjectile {
    public static final int KIND_WATER = 0;
    public static final int KIND_BLOOD = 1;
    /** 命中判定的作用半径（类喷溅药水）。 */
    public static final double AREA_RADIUS = 3.5;

    private static final EntityDataAccessor<Byte> KIND =
        SynchedEntityData.defineId(LiquidOrbEntity.class, EntityDataSerializers.BYTE);

    /** 血红粒子的颜色（DustParticleEffect 用 0xRRGGBB）。 */
    public static final int BLOOD_COLOR = 0x8A1010;
    /** 水色粒子的颜色。 */
    public static final int WATER_COLOR = 0x4FC3FF;

    private int flightTicks;

    public LiquidOrbEntity(EntityType<? extends LiquidOrbEntity> type, Level world) {
        super(type, world);
    }

    public LiquidOrbEntity(Level world, double x, double y, double z, int kind, LivingEntity thrower) {
        super(GeneratedMod.LIQUID_ORB, x, y, z, world, ItemStack.EMPTY);
        this.entityData.set(KIND, (byte) kind);
        setOwner(thrower);
        setNoGravity(true); // 重力自己逐 tick 加（见 tick），免掉原版掉落曲线与自写弹道打架
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, (byte) KIND_WATER);
    }

    public int getKind() {
        return this.entityData.get(KIND);
    }

    public boolean isBlood() {
        return getKind() == KIND_BLOOD;
    }

    @Override
    protected Item getDefaultItem() {
        return net.minecraft.world.item.Items.AIR;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    /** 出手初速（沿准星）；重力 0.05/tick²，和喷溅药水同手感。 */
    public void launch(Vec3 direction, double power) {
        setDeltaMovement(direction.normalize().scale(power));
        hurtMarked = true;
    }

    @Override
    public void tick() {
        this.baseTick(); // 保留原版火/虚空等基础记账；age 自增自己来（baseTick 不动它）
        this.tickCount++;
        Level world = level();
        Vec3 vel = getDeltaMovement().add(0.0, -0.05, 0.0).scale(0.998);
        Vec3 from = position();
        Vec3 to = from.add(vel);

        if (world.isClientSide) {
            // 客户端本地积分同一条抛物线，位置由服务端每 tick 微调
            setPos(to);
            setDeltaMovement(vel);
            updateRotation();
            return;
        }

        flightTicks++;
        if (flightTicks > 400) {
            burst((ServerLevel) world, from);
            return;
        }

        BlockHitResult blockHit = world.clip(new ClipContext(from, to,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (blockHit != null && blockHit.getType() == HitResult.Type.MISS) blockHit = null;
        Vec3 entityEnd = blockHit != null ? blockHit.getLocation() : to;
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(world, this, from, entityEnd,
            getBoundingBox().expandTowards(vel).inflate(0.15), this::orbCanHit,
            ProjectileUtil.computeMargin(this));

        if (entityHit != null) {
            burst((ServerLevel) world, entityHit.getEntity().getBoundingBox().getCenter());
            return;
        }
        if (blockHit != null) {
            burst((ServerLevel) world, blockHit.getLocation());
            return;
        }

        setPos(to);
        setDeltaMovement(vel);
        hurtMarked = true;
        updateRotation();
    }

    private boolean orbCanHit(Entity entity) {
        if (entity == getOwner() || !entity.isAlive() || entity.isSpectator()) return false;
        return entity instanceof LivingEntity;
    }

    /**
     * 落点附近吃 AOE 的生物：先用爆点外扩 AREA_RADIUS 的立方粗筛，再按
     * "爆点 → 生物碰撞箱最近点"的精确距离过滤。半身在圈内、站在台阶/垫高方块上
     * 的生物都算打到（原版喷溅药水也是碰撞箱口径），不会再出现"贴脸却吃不到"。
     */
    private static List<LivingEntity> nearbyTargets(ServerLevel world, Vec3 at) {
        AABB area = new AABB(at, at).inflate(AREA_RADIUS);
        return world.getEntitiesOfClass(LivingEntity.class, area, e -> withinArea(e, at));
    }

    private static boolean withinArea(LivingEntity entity, Vec3 at) {
        if (!entity.isAlive()) return false;
        AABB box = entity.getBoundingBox();
        double dx = Math.max(Math.max(box.minX - at.x, 0.0), at.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - at.y, 0.0), at.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - at.z, 0.0), at.z - box.maxZ);
        return dx * dx + dy * dy + dz * dz <= AREA_RADIUS * AREA_RADIUS;
    }

    /** 炸开声只给"投它的人"听：服务端单独发一条音效包给主人，别人什么都听不见。 */
    private void playOwnerSound(ServerLevel world, SoundEvent sound, SoundSource category,
                                double x, double y, double z, float volume, float pitch) {
        Entity owner = getOwner();
        if (owner != null) GeneratedMod.playPrivateSound(world.getServer(), owner.getUUID(),
            sound, category, x, y, z, volume, pitch);
    }

    /** 炸开：粒子 + 类喷溅药水 AOE + （血球）血迹投放，然后自毁。 */
    private void burst(ServerLevel world, Vec3 at) {
        boolean blood = isBlood();
        if (blood) {
            world.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 26, 0.3, 0.25, 0.3, 0.0);
            world.sendParticles(new DustParticleOptions(BLOOD_COLOR, 1.2F),
                at.x, at.y, at.z, 60, 0.5, 0.4, 0.5, 0.06);
            world.sendParticles(ParticleTypes.CRIMSON_SPORE, at.x, at.y, at.z, 18, 0.45, 0.35, 0.45, 0.02);
            playOwnerSound(world, SoundEvents.GENERIC_SPLASH,
                SoundSource.PLAYERS, at.x, at.y, at.z, 0.9F, 0.6F);
        } else {
            world.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 30, 0.35, 0.3, 0.35, 0.0);
            world.sendParticles(ParticleTypes.EFFECT, at.x, at.y, at.z, 24, 0.4, 0.35, 0.4, 0.02);
            world.sendParticles(ParticleTypes.DRIPPING_WATER, at.x, at.y + 0.3, at.z, 14, 0.3, 0.25, 0.3, 0.0);
            playOwnerSound(world, SoundEvents.GENERIC_SPLASH,
                SoundSource.PLAYERS, at.x, at.y, at.z, 0.9F, 1.15F);
        }

        if (blood) {
            // 染血恢复类喷溅药水 AOE（第 20 条：染血什么的都要 AOE）：
            // 砸中生物、砸中方块、飞太远自爆，落点半径内所有生物都挂 30s 染血。
            // 判定按"爆点到生物碰撞箱最近点"的距离，不再按脚底中心——
            // 这就是上一版边缘怪、高低差上的怪吃不到的病根（爆点抬在胸口、
            // 被测点却在脚底，斜边距离虚高，3.5 格实际只剩两三格）。
            for (LivingEntity victim : nearbyTargets(world, at)) {
                victim.addEffect(new MobEffectInstance(GeneratedMod.BLOOD_STAINED,
                    LiquidControlSystem.SOAK_DURATION_TICKS, 0, false, true));
            }
        } else {
            // 水球：范围内所有生物挂 30s 潮湿
            //（避水术开着的人由原版施加检查直接拦下）
            for (LivingEntity victim : nearbyTargets(world, at)) {
                MoistBridge.apply(victim, LiquidControlSystem.SOAK_DURATION_TICKS, 0);
            }
        }

        if (blood) {
            Entity cause = getOwner();
            LiquidControlSystem.onBloodOrbImpact(world, at, cause instanceof Entity source ? source : this);
        }
        discard();
    }
}
