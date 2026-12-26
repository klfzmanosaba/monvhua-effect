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

import cn.blockforge.generated.modc6a83298.LiquidControlSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 液体操控·落笔成画的画灵「绝不攻击召唤者」硬闸（本 bug 修复）。
 *
 * 之前只靠 protectOwners 每 0.8 秒把瞄着主人的目标摘一次——16 tick 的窗口里
 * 僵尸足够挥一拳、骷髅足够射一箭，敌对/中立生物照样打得到召唤者。
 * setTarget 是全部 AI 目标选择的必经收口（锁定目标类 Goal、中立生物被激怒的
 * 反击、护主反打都从这里走），在 HEAD 直接拦下"把召唤者设为目标"这一次赋值：
 * 画灵从头到尾锁不上主人，攻击动作自然无从发起。
 * 只取消"目标是画灵的召唤者"这一种赋值，别的目标（怪物、别的玩家）照常，
 * 狗护主等 AI 不受影响；伤害兜底见 LiquidControlSystem.allowDamage。
 */
@Mixin(Mob.class)
public abstract class MobEntityPaintOwnerMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void hiromagic$paintNeverTargetsOwner(LivingEntity target, CallbackInfo ci) {
        if (target instanceof ServerPlayer player
            && LiquidControlSystem.isPaintOf((Entity) (Object) this, player)) {
            ci.cancel();
        }
    }
}
