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
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import cn.blockforge.generated.modc6a83298.client.PourClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * 浇灌动画（第一人称）：原版第一人称持物时看不到手臂模型，
 * 拉弓/三叉戟/吃东西都是直接转动"手持物品"的矩阵——这里同样如此。
 * 在 renderFirstPersonItem 自己 push 之后注入：先绕屏幕下方的肩膀枢轴
 * 旋转（抬臂/翻腕），再整体平移（向内收、抬高、拉近），
 * pop 由原版负责，只影响这一只手。
 */
@Mixin(ItemInHandRenderer.class)
public class PourHeldItemFirstPersonMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void hiromagic$pourTransform(AbstractClientPlayer player, float tickDelta, float pitch,
                                         InteractionHand hand, float swingProgress, ItemStack stack, float equipProgress,
                                         PoseStack matrices, MultiBufferSource vertexConsumers,
                                         int light, CallbackInfo ci) {
        int tick = PourClientState.tickOf(player.getUUID());
        if (tick < 0) return;
        float s = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        boolean main = hand == InteractionHand.MAIN_HAND;
        float[] fx = main
            ? PourClientState.weaponFirstPerson(tick, s)
            : PourClientState.potionFirstPerson(tick, s);
        float side = main ? s : -s;
        float pivotX = PourClientState.firstPersonPivotX(side);
        float pivotY = PourClientState.firstPersonPivotY();
        float pivotZ = PourClientState.firstPersonPivotZ();
        matrices.translate(pivotX, pivotY, pivotZ);
        matrices.mulPose(Axis.ZP.rotationDegrees(fx[0]));
        matrices.translate(-pivotX, -pivotY, -pivotZ);
        matrices.translate(fx[1], fx[2], fx[3]);
    }
}
