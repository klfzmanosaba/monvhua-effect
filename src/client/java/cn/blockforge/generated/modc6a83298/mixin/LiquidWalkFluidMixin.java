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

package cn.blockforge.generated.modc6a83298.mixin;

import cn.blockforge.generated.modc6a83298.client.LiquidClientState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 液体操控·避水术（客户端）：把水声明成"可站立的流体"（原版山羊踏雪粉用的同一个钩子）。
 *
 * 1.21.8 的 LivingEntity.travel() 判定是：
 *   (isTouchingWater() || isInLava()) && shouldSwimInFluids() && !canWalkOnFluid(脚下方块流体)
 *   → travelInFluid()（游泳物理：水阻 0.8、加速度×0.02、不能登台阶、不能跳）
 * 踏进水面前后玩家判成"脚踩水里"，整套陆地移动手感（走、跑、跳、自动登台阶）都会变成狗刨，
 * 从水面走不出岸正是卡在这。canWalkOnFluid 返回 true 后走 travelMidAir()——
 * 和站在空气里完全同一套物理，水面这块"看不见的地板"由 LiquidWaterWalkMixin 负责托住。
 *
 * 只对本地玩家生效（服务端玩家的移动以客户端上报为准，这边改了没有意义还会引入分歧）；
 * 下蹲 = 主动入水，照常恢复游泳物理。
 */
@Mixin(LivingEntity.class)
public abstract class LiquidWalkFluidMixin {

    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void hiromagic$avoidWaterStandsOnWater(FluidState state, CallbackInfoReturnable<Boolean> cir) {
        if (!state.is(FluidTags.WATER)) return;
        if (!((Object) this instanceof LocalPlayer player)) return;
        if (player.isShiftKeyDown()) return;
        if (LiquidClientState.canWalkOnWater()) {
            cir.setReturnValue(true);
        }
    }
}
