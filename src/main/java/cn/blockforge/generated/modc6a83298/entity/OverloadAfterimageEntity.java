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

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 过载超加速留下的短暂全身残影；皮肤和动作由客户端从主人玩家复制。 */
public final class OverloadAfterimageEntity extends Entity {
    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(
        OverloadAfterimageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(
        OverloadAfterimageEntity.class, EntityDataSerializers.INT);
    private static final int LIFE_TICKS = 14;
    private int tickCount;

    public OverloadAfterimageEntity(EntityType<? extends OverloadAfterimageEntity> type, Level world) {
        super(type, world);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(COLOR, 0xFFFF2020);
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput view) {
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput view) {
    }

    public void setAfterimageData(Entity owner, int color) {
        entityData.set(OWNER_ID, owner.getId());
        entityData.set(COLOR, color | 0xFF000000);
        tickCount = 0;
    }

    public int getOwnerId() {
        return entityData.get(OWNER_ID);
    }

    public int getColor() {
        return entityData.get(COLOR);
    }

    @Override
    public void tick() {
        super.tick();
        if (++tickCount > LIFE_TICKS) discard();
        if (!level().isClientSide && tickCount > 2 && level() instanceof ServerLevel world
            && world.getEntity(getOwnerId()) == null) discard();
    }

    /** 残影无视一切伤害（1.21.8 抽象方法）：它就是一抹正在消散的余像。 */
    @Override
    public boolean hurtServer(ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    /** 纯视觉效果：不挡人、不互推、瞄不到。 */
    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith(net.minecraft.world.entity.Entity other) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
