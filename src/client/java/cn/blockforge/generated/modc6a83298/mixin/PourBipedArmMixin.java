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

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import cn.blockforge.generated.modc6a83298.client.PourClientState;
import cn.blockforge.generated.modc6a83298.client.PourRenderStateAccess;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/**
 * 浇灌动画（第三人称/看别人）：原版吃东西是 positionArm 直接改手臂
 * pitch/yaw/roll，这里在同一个函数末尾接管——正在浇灌的玩家，
 * 两条手臂的角度整体换成 PourClientState 编排的抬臂/翻腕/外旋姿态。
 * 原版模型没有小臂和手腕，"手腕翻转"直接作用在整根大臂上（用户确认的做法）。
 * 手持物品和袖子由模型矩阵父子带跟随，无需单独处理。
 */
@Mixin(HumanoidModel.class)
public abstract class PourBipedArmMixin {
    @Shadow
    @Final
    public ModelPart rightArm;
    @Shadow
    @Final
    public ModelPart leftArm;

    @Inject(method = "poseRightArm(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/client/model/HumanoidModel$ArmPose;)V", at = @At("TAIL"))
    private void hiromagic$pourRightArm(HumanoidRenderState state, HumanoidModel.ArmPose pose, CallbackInfo ci) {
        hiromagic$applyPose(state, this.rightArm, false);
    }

    @Inject(method = "poseLeftArm(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/client/model/HumanoidModel$ArmPose;)V", at = @At("TAIL"))
    private void hiromagic$pourLeftArm(HumanoidRenderState state, HumanoidModel.ArmPose pose, CallbackInfo ci) {
        hiromagic$applyPose(state, this.leftArm, true);
    }

    @Unique
    private void hiromagic$applyPose(HumanoidRenderState state, ModelPart arm, boolean leftArm) {
        if (!(state instanceof PourRenderStateAccess access)) return;
        int tick = access.hiromagic$pourTick();
        if (tick < 0) return;
        boolean potionHere = access.hiromagic$potionOnLeft() == leftArm;
        float[] pose = potionHere
            ? PourClientState.potionPose(tick, leftArm)
            : PourClientState.weaponPose(tick, leftArm);
        arm.xRot = pose[0];
        arm.yRot = pose[1];
        arm.zRot = pose[2];
    }
}
