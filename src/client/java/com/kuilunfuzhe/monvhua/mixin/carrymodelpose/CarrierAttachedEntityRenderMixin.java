package com.kuilunfuzhe.monvhua.mixin.carrymodelpose;

import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachedRenderMath;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachmentRenderState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarriedPlayerPoseRenderer;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryDragSkeletalRenderer;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class CarrierAttachedEntityRenderMixin {

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void monvhua$renderAttachedCarriedEntity(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (!(state instanceof PlayerRenderState playerState) || CarryAttachmentRenderState.isRenderingAttachedCarriedEntity() || !CarryPoseClientState.isCarrier(playerState.id)) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}

		int carriedId = CarryPoseClientState.getCarrierId(playerState.id);
		if (carriedId < 0) {
			return;
		}

		Entity carried = client.level.getEntity(carriedId);
		if (carried == null) {
			return;
		}

		Entity carrier = client.level.getEntity(playerState.id);
		if (carrier == null) {
			return;
		}

		float tickProgress = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();

		matrices.pushPose();
		CarryAttachedRenderMath.applyAttachedTransform(matrices, carrier, carried);

		CarryAttachmentRenderState.beginAttachedCarriedEntityRender(carried);
		try {
			if (!CarryDragSkeletalRenderer.renderIfDragCarried(carried, matrices, vertexConsumers, light, false)
					&& !CarriedPlayerPoseRenderer.render(dispatcher, carried, tickProgress, matrices, vertexConsumers, light, false)) {
				dispatcher.render(carried, 0.0D, 0.0D, 0.0D, tickProgress, matrices, vertexConsumers, light);
			}
		} finally {
			CarryAttachmentRenderState.endAttachedCarriedEntityRender();
			matrices.popPose();
		}
	}
}
