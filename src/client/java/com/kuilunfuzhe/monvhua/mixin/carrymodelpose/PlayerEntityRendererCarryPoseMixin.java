package com.kuilunfuzhe.monvhua.mixin.carrymodelpose;

import com.kuilunfuzhe.monvhua.compat.EmfCompat;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachedRenderMath;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachmentRenderState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseClientState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseModelApplier;
import com.kuilunfuzhe.monvhua.features.hold_hands.HoldHandsSkeletalArmRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class PlayerEntityRendererCarryPoseMixin {
	@Shadow
	public abstract EntityModel<?> getModel();

	@Unique
	private static boolean lockedAttachedCarriedRotation;
	@Unique
	private static float lockedAttachedCarriedBodyYaw;
	@Unique
	private static float lockedAttachedCarriedRelativeHeadYaw;
	@Unique
	private static float lockedAttachedCarriedPitch;
	@Unique
	private static boolean hiddenFirstPersonCarriedHead;
	@Unique
	private static boolean hiddenFirstPersonCarriedHeadVisible;
	@Unique
	private static boolean hiddenFirstPersonCarriedHatVisible;

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
	private void monvhua$lockAttachedCarriedEntityRotation(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (!CarryAttachmentRenderState.isRenderingAttachedCarriedEntity()) {
			return;
		}

		lockedAttachedCarriedRotation = true;
		lockedAttachedCarriedBodyYaw = state.bodyRot;
		lockedAttachedCarriedRelativeHeadYaw = state.yRot;
		lockedAttachedCarriedPitch = state.xRot;

		state.bodyRot = 0.0F;
		state.yRot = 0.0F;
		state.xRot = 0.0F;
	}

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
	private void monvhua$restoreAttachedCarriedEntityRotation(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		monvhua$endCarryPoseRenderContext(state);
		monvhua$restoreFirstPersonCarriedPlayerHead();

		if (!lockedAttachedCarriedRotation) {
			return;
		}

		state.bodyRot = lockedAttachedCarriedBodyYaw;
		state.yRot = lockedAttachedCarriedRelativeHeadYaw;
		state.xRot = lockedAttachedCarriedPitch;
		lockedAttachedCarriedRotation = false;
	}

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 1, shift = At.Shift.AFTER))
	private void monvhua$applyCarriedPlayerTransform(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (!monvhua$shouldUseCarriedTransform(state)) {
			return;
		}

		matrices.pushPose();
		CarryAttachedRenderMath.applyCarriedModelHorizontalTransform(matrices, state.scale, monvhua$isDragCarriedTransform(state));
	}

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void monvhua$restoreCarriedPlayerTransform(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (monvhua$shouldUseCarriedTransform(state)) {
			matrices.popPose();
		}
	}

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", shift = At.Shift.BEFORE), require = 1)
	private void monvhua$reapplyCarryPoseBeforeModelRender(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (!(state instanceof PlayerRenderState playerState) || !(getModel() instanceof PlayerModel playerModel)) {
			return;
		}

		monvhua$syncEmfCarrierUpperBodyAnimationState(playerState, playerModel);
		HoldHandsSkeletalArmRenderer.hideVanillaArm(playerState, playerModel);
		CarryPoseModelApplier.beginRenderContext(playerModel, playerState);
		CarryPoseModelApplier.apply(playerModel, playerState);
		monvhua$hideFirstPersonCarriedPlayerHead(state);
	}

	@Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", shift = At.Shift.AFTER), require = 1)
	private void monvhua$renderHoldHandsSkeletalArm(LivingEntityRenderState state, PoseStack matrices, MultiBufferSource vertexConsumers, int light, CallbackInfo ci) {
		if (!(state instanceof PlayerRenderState playerState) || !(getModel() instanceof PlayerModel playerModel)) {
			return;
		}
		HoldHandsSkeletalArmRenderer.renderHeldArmAndRestore(playerState, playerModel, matrices, vertexConsumers, light);
	}

	@Unique
	private void monvhua$syncEmfCarrierUpperBodyAnimationState(PlayerRenderState playerState, PlayerModel playerModel) {
		Player player = monvhua$getRenderedPlayer(playerState.id);
		if (player != null) {
			EmfCompat.resumeCarrierAnimations(player);
		}
	}

	@Unique
	private static Player monvhua$getRenderedPlayer(int entityId) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return null;
		}

		Entity entity = client.level.getEntity(entityId);
		return entity instanceof Player player ? player : null;
	}

	@Unique
	private void monvhua$endCarryPoseRenderContext(LivingEntityRenderState state) {
		if (state instanceof PlayerRenderState playerState && getModel() instanceof PlayerModel playerModel) {
			HoldHandsSkeletalArmRenderer.restoreVanillaArm(playerModel);
			CarryPoseModelApplier.endRenderContext(playerModel, playerState);
		}
	}

	@Unique
	private void monvhua$hideFirstPersonCarriedPlayerHead(LivingEntityRenderState state) {
		if (hiddenFirstPersonCarriedHead || !CarryAttachmentRenderState.isRenderingFirstPersonSelfCarriedEntity() || !(state instanceof PlayerRenderState) || !(getModel() instanceof PlayerModel playerModel)) {
			return;
		}

		hiddenFirstPersonCarriedHead = true;
		hiddenFirstPersonCarriedHeadVisible = playerModel.head.visible;
		hiddenFirstPersonCarriedHatVisible = playerModel.hat.visible;
		playerModel.head.visible = false;
		playerModel.hat.visible = false;
	}

	@Unique
	private void monvhua$restoreFirstPersonCarriedPlayerHead() {
		if (!hiddenFirstPersonCarriedHead || !(getModel() instanceof PlayerModel playerModel)) {
			return;
		}

		playerModel.head.visible = hiddenFirstPersonCarriedHeadVisible;
		playerModel.hat.visible = hiddenFirstPersonCarriedHatVisible;
		hiddenFirstPersonCarriedHead = false;
	}

	@Unique
	private static boolean monvhua$shouldUseCarriedTransform(LivingEntityRenderState state) {
		if (CarryAttachmentRenderState.isRenderingAttachedCarriedEntity()) {
			return !CarryAttachmentRenderState.isRenderingAnimalAttachment();
		}
		return state instanceof PlayerRenderState playerState && CarryPoseClientState.isCarried(playerState.id);
	}

	@Unique
	private static boolean monvhua$isDragCarriedTransform(LivingEntityRenderState state) {
		if (CarryAttachmentRenderState.isRenderingAttachedCarriedEntity()) {
			int entityId = CarryAttachmentRenderState.getRenderingAttachedCarriedEntityId();
			return entityId >= 0 && CarryPoseClientState.isDragCarried(entityId);
		}
		return state instanceof PlayerRenderState playerState && CarryPoseClientState.isDragCarried(playerState.id);
	}
}
