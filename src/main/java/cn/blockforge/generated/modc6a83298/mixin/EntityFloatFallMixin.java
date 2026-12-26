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

import cn.blockforge.generated.modc6a83298.FloatSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 漂浮·被动"缓降"的伤害侧闸门。1.21.8 的原版摔落结算全部收在 Entity.fall 里：
 * 下落时在这里累计 fallDistance，落地时经 Block.onLandedUpon → handleFallDamage 扣血。
 * 带 Floating 标签且未被沉默的玩家直接把整段拦掉——不掉血、不累计，顺手把 fallDistance 清零。
 * 之所以要"重置摔落距离"而不是只免伤：用户那边的骨折类模组只看掉落距离就给效果，
 * 只拦伤害那一份距离数据还在，照样会被判骨折。FloatSystem 每 tick 再抹一次兜底。
 * 被沉默时被动失效，这里不再拦（距离、伤害、骨折判定全部回归原版），
 * 伤害上限交给 LivingEntityFloatFallCapMixin 封顶 4 颗心。
 */
@Mixin(Entity.class)
public abstract class EntityFloatFallMixin {

    @Inject(method = "checkFallDamage(DZLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
        at = @At("HEAD"), cancellable = true)
    private void hiromagic$softLanding(double velocityY, boolean onGround, BlockState state, BlockPos pos,
                                       CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player
            && player.getTags().contains(FloatSystem.FLOAT_TAG)
            && !player.getTags().contains(FloatSystem.SILENCED_TAG)) {
            player.fallDistance = 0.0;
            ci.cancel();
        }
    }
}
