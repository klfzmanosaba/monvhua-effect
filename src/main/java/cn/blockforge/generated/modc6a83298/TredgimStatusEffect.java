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

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 特雷德基姆：每 25 tick 造成 1 点魔法伤害，并把生命上限再压低半颗心；
 * 玩家在效果持续期间带有 Silenced 标签。
 */
public final class TredgimStatusEffect extends MobEffect {
    public TredgimStatusEffect() {
        super(MobEffectCategory.HARMFUL, 0x5A2A6A);
    }

    @Override
    public boolean applyEffectTick(ServerLevel world, LivingEntity entity, int amplifier) {
        // 注意：1.21 起 applyUpdateEffect 返回 false 会被游戏当作"效果结束"，
        // 当场把这个效果实例移除——这就是之前"喝下去只持续 1 tick"的根源。
        // 无限时长效果必须恒返回 true，伤害周期用 entity.age 控制在每 25 tick（1.25 秒）一次。
        if (entity.tickCount % 25 == 0) {
            entity.hurtServer(world, entity.damageSources().magic(), 1.0F);
            WitchBrewSystem.claimSilence(entity);
            // 原版需求：每 1.25 秒压半颗心上限，持续叠加直到死亡。
            WitchBrewSystem.reduceTredgimHealth(entity);
        }
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int remainingDuration, int amplifier) {
        // 无限时长效果的 remainingDuration 是 -1，不能按剩余时长取模；这里交给 entity.age 控制 25 tick 周期。
        return true;
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        WitchBrewSystem.claimSilence(entity);
    }

    @Override
    public void onMobRemoved(ServerLevel world, LivingEntity entity, int amplifier, Entity.RemovalReason reason) {
        WitchBrewSystem.releaseSilence(entity);
    }
}
