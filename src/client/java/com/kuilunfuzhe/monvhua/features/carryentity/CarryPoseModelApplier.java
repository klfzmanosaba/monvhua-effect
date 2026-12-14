package com.kuilunfuzhe.monvhua.features.carryentity;

import com.kuilunfuzhe.monvhua.features.gravity.GravityExtractPoseClientState;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.StateS2C;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.Entity;

/**
 * Applies Monvhua carry poses to the current player model instance.
 * <p>
 * Carrier pose intentionally only overrides upper-body parts so leg movement can still be supplied by vanilla/EMF.
 * Carried pose remains a full-body forced pose.
 * </p>
 */
public final class CarryPoseModelApplier {
	private static PlayerModel currentRenderModel;
	private static PlayerRenderState currentRenderState;
	private static int currentRenderDepth;
	private static int suppressedPartPoseDepth;

	private CarryPoseModelApplier() {
	}

	public static void beginRenderContext(PlayerModel model, PlayerRenderState state) {
		currentRenderModel = model;
		currentRenderState = state;
		currentRenderDepth++;
	}

	public static void endRenderContext(PlayerModel model, PlayerRenderState state) {
		if (currentRenderDepth > 0) {
			currentRenderDepth--;
		}
		if (currentRenderDepth == 0 || currentRenderModel == model || currentRenderState == state) {
			currentRenderModel = null;
			currentRenderState = null;
			currentRenderDepth = 0;
		}
	}

	public static void beginSuppressPartPose() {
		suppressedPartPoseDepth++;
	}

	public static void endSuppressPartPose() {
		if (suppressedPartPoseDepth > 0) {
			suppressedPartPoseDepth--;
		}
	}

	public static boolean isPartPoseSuppressed() {
		return suppressedPartPoseDepth > 0;
	}

	public static void applyCurrentRenderContextBeforePartRender(ModelPart part) {
		if (isPartPoseSuppressed()) {
			return;
		}
		PlayerModel model = currentRenderModel;
		PlayerRenderState state = currentRenderState;
		if (model == null || state == null) {
			return;
		}
		if (CarryPoseClientState.isAnyCarrier(state.id)) {
			applyCarrierPartPose(model, part);
		} else if (CarryPoseClientState.isCarried(state.id)) {
			applyCarriedPose(model, state.id);
		}

		//等待日后我亲自处理 ——冰

	    //else if (GravityExtractPoseClientState.isActive(state.id)) {
		//	applyGravityExtractPartPose(model, part);
		//}
	}

	public static boolean isRenderingCarrierPose() {
		return currentRenderState != null && CarryPoseClientState.isAnyCarrier(currentRenderState.id);
	}

	public static boolean isRenderingCarriedPose() {
		return currentRenderState != null && CarryPoseClientState.isCarried(currentRenderState.id);
	}

	public static boolean isCurrentRightArmPart(ModelPart part) {
		return currentRenderModel != null && (part == currentRenderModel.rightArm || part == currentRenderModel.rightSleeve);
	}

	public static boolean isCurrentLeftArmPart(ModelPart part) {
		return currentRenderModel != null && (part == currentRenderModel.leftArm || part == currentRenderModel.leftSleeve);
	}

	public static void applyCarrierRightArmPose(ModelPart part) {
		if (part == null) {
			return;
		}
		part.xRot = CarryPoseTuning.CARRIER_RIGHT_ARM_PITCH;
		part.yRot = CarryPoseTuning.CARRIER_RIGHT_ARM_YAW;
		part.zRot = CarryPoseTuning.CARRIER_RIGHT_ARM_ROLL;
	}

	public static void applyCarrierLeftArmPose(ModelPart part) {
		if (part == null) {
			return;
		}
		part.xRot = CarryPoseTuning.CARRIER_LEFT_ARM_PITCH;
		part.yRot = CarryPoseTuning.CARRIER_LEFT_ARM_YAW;
		part.zRot = CarryPoseTuning.CARRIER_LEFT_ARM_ROLL;
	}

	public static void applyCarrierRightArmPoseToMatrix(PoseStack matrices) {
		if (matrices != null) {
			matrices.mulPose(new org.joml.Quaternionf()
					.rotateZ(CarryPoseTuning.CARRIER_RIGHT_ARM_ROLL)
					.rotateY(CarryPoseTuning.CARRIER_RIGHT_ARM_YAW)
					.rotateX(CarryPoseTuning.CARRIER_RIGHT_ARM_PITCH));
		}
	}

	public static void applyCarrierLeftArmPoseToMatrix(PoseStack matrices) {
		if (matrices != null) {
			matrices.mulPose(new org.joml.Quaternionf()
					.rotateZ(CarryPoseTuning.CARRIER_LEFT_ARM_ROLL)
					.rotateY(CarryPoseTuning.CARRIER_LEFT_ARM_YAW)
					.rotateX(CarryPoseTuning.CARRIER_LEFT_ARM_PITCH));
		}
	}

	public static void apply(PlayerModel model, PlayerRenderState state) {
		if (CarryPoseClientState.isAnyCarrier(state.id)) {
			applyCarrierPose(model);
		} else if (CarryPoseClientState.isCarried(state.id)) {
			applyCarriedPose(model, state.id);
		}
		//if (GravityExtractPoseClientState.isActive(state.id)) {
		//	applyGravityExtractPose(model);
		//}
	}

	public static void applyGravityExtractPose(PlayerModel model) {
		applyGravityExtractRightArmPose(model.rightArm);
	}

	public static void applyGravityExtractRightArmPose(ModelPart part) {
		if (part == null) {
			return;
		}
		part.xRot = (float) Math.toRadians(-165.0D);
		part.yRot = (float) Math.toRadians(8.0D);
		part.zRot = (float) Math.toRadians(8.0D);
	}

	private static void applyGravityExtractPartPose(PlayerModel model, ModelPart part) {
		if (part == model.rightArm) {
			applyGravityExtractRightArmPose(part);
			return;
		}
	}

	private static void applyCarrierPose(PlayerModel model) {
		model.body.xRot = CarryPoseTuning.CARRIER_BODY_PITCH;
		applyCarrierRightArmPose(model.rightArm);
		applyCarrierRightArmPose(model.rightSleeve);
		applyCarrierLeftArmPose(model.leftArm);
		applyCarrierLeftArmPose(model.leftSleeve);
	}

	private static void applyCarrierPartPose(PlayerModel model, ModelPart part) {
		if (part == model.body) {
			model.body.xRot = CarryPoseTuning.CARRIER_BODY_PITCH;
			return;
		}
		if (part == model.rightArm || part == model.rightSleeve) {
			applyCarrierRightArmPose(part);
			return;
		}
		if (part == model.leftArm || part == model.leftSleeve) {
			applyCarrierLeftArmPose(part);
		}
	}

	private static void applyCarriedPose(PlayerModel model, int entityId) {
		// 身体
		if (CarryPoseClientState.isDragCarried(entityId)) {
			applyCarriedDragPose(model, entityId);
			return;
		}
		model.body.xRot = CarryPoseTuning.BODY_PITCH + CarryPoseTuning.CUSTOM_BODY_PITCH;
		model.body.yRot = CarryPoseTuning.BODY_YAW + CarryPoseTuning.CUSTOM_BODY_YAW;
		model.body.zRot = CarryPoseTuning.BODY_ROLL + CarryPoseTuning.CUSTOM_BODY_ROLL;

		// 手臂（环颈）
		model.rightArm.xRot = CarryPoseTuning.RIGHT_ARM_PITCH + CarryPoseTuning.CUSTOM_RIGHT_ARM_PITCH;
		model.rightArm.yRot = CarryPoseTuning.RIGHT_ARM_YAW + CarryPoseTuning.CUSTOM_RIGHT_ARM_YAW;
		model.rightArm.zRot = CarryPoseTuning.RIGHT_ARM_ROLL + CarryPoseTuning.CUSTOM_RIGHT_ARM_ROLL;
		model.leftArm.xRot = CarryPoseTuning.LEFT_ARM_PITCH + CarryPoseTuning.CUSTOM_LEFT_ARM_PITCH;
		model.leftArm.yRot = CarryPoseTuning.LEFT_ARM_YAW + CarryPoseTuning.CUSTOM_LEFT_ARM_YAW;
		model.leftArm.zRot = CarryPoseTuning.LEFT_ARM_ROLL + CarryPoseTuning.CUSTOM_LEFT_ARM_ROLL;

		// 双腿（弯曲自然下垂）
		model.rightLeg.xRot = CarryPoseTuning.RIGHT_LEG_PITCH + CarryPoseTuning.CUSTOM_RIGHT_LEG_PITCH;
		model.rightLeg.yRot = CarryPoseTuning.RIGHT_LEG_YAW + CarryPoseTuning.CUSTOM_RIGHT_LEG_YAW;
		model.rightLeg.zRot = CarryPoseTuning.RIGHT_LEG_ROLL + CarryPoseTuning.CUSTOM_RIGHT_LEG_ROLL;
		model.leftLeg.xRot = CarryPoseTuning.LEFT_LEG_PITCH + CarryPoseTuning.CUSTOM_LEFT_LEG_PITCH;
		model.leftLeg.yRot = CarryPoseTuning.LEFT_LEG_YAW + CarryPoseTuning.CUSTOM_LEFT_LEG_YAW;
		model.leftLeg.zRot = CarryPoseTuning.LEFT_LEG_ROLL + CarryPoseTuning.CUSTOM_LEFT_LEG_ROLL;

		// 头部（后仰，可配合颈部环抱效果）
		model.head.xRot = CarryPoseTuning.HEAD_PITCH + CarryPoseTuning.CUSTOM_HEAD_PITCH;
		model.head.yRot = CarryPoseTuning.HEAD_YAW + CarryPoseTuning.CUSTOM_HEAD_YAW;
		model.head.zRot = CarryPoseTuning.HEAD_ROLL + CarryPoseTuning.CUSTOM_HEAD_ROLL;
		updateCarriedHeadViewRotation(entityId);
		if (CarriedPlayerViewState.shouldApplyHeadViewRotation(entityId)) {
			model.head.xRot = CarriedPlayerViewState.getHeadPitchRadians();
			model.head.yRot = CarriedPlayerViewState.getHeadYawRadians();
		}
	}

	private static void applyCarriedDragPose(PlayerModel model, int entityId) {
		model.body.xRot = CarryPoseTuning.DRAG_BODY_PITCH;
		model.body.yRot = CarryPoseTuning.DRAG_BODY_YAW;
		model.body.zRot = CarryPoseTuning.DRAG_BODY_ROLL;

		model.rightArm.xRot = CarryPoseTuning.DRAG_RIGHT_ARM_PITCH;
		model.rightArm.yRot = CarryPoseTuning.DRAG_RIGHT_ARM_YAW;
		model.rightArm.zRot = CarryPoseTuning.DRAG_RIGHT_ARM_ROLL;
		model.leftArm.xRot = CarryPoseTuning.DRAG_LEFT_ARM_PITCH;
		model.leftArm.yRot = CarryPoseTuning.DRAG_LEFT_ARM_YAW;
		model.leftArm.zRot = CarryPoseTuning.DRAG_LEFT_ARM_ROLL;

		model.rightLeg.xRot = CarryPoseTuning.DRAG_RIGHT_LEG_PITCH;
		model.rightLeg.yRot = CarryPoseTuning.DRAG_RIGHT_LEG_YAW;
		model.rightLeg.zRot = CarryPoseTuning.DRAG_RIGHT_LEG_ROLL;
		model.leftLeg.xRot = CarryPoseTuning.DRAG_LEFT_LEG_PITCH;
		model.leftLeg.yRot = CarryPoseTuning.DRAG_LEFT_LEG_YAW;
		model.leftLeg.zRot = CarryPoseTuning.DRAG_LEFT_LEG_ROLL;

		model.head.xRot = CarryPoseTuning.DRAG_HEAD_PITCH;
		model.head.yRot = CarryPoseTuning.DRAG_HEAD_YAW;
		model.head.zRot = CarryPoseTuning.DRAG_HEAD_ROLL;
		updateCarriedHeadViewRotation(entityId);
		if (CarriedPlayerViewState.shouldApplyHeadViewRotation(entityId)) {
			model.head.xRot = CarriedPlayerViewState.getHeadPitchRadians();
			model.head.yRot = CarriedPlayerViewState.getHeadYawRadians();
		}
	}

	private static void updateCarriedHeadViewRotation(int entityId) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}

		Entity carried = client.level.getEntity(entityId);
		if (carried == null) {
			return;
		}

		int carrierId = CarryPoseClientState.getPartnerId(entityId);
		if (carrierId < 0) {
			return;
		}

		Entity carrier = client.level.getEntity(carrierId);
		if (carrier == null) {
			return;
		}

		boolean dragPose = CarryPoseClientState.isDragCarried(entityId);
		if (!dragPose && carried == client.player) {
			CarriedPlayerViewState.updatePrincessHeadViewRotationFromLocalView(carried, carrier);
			return;
		}
		if (!dragPose) {
			StateS2C headView = CarryPoseClientState.getPrincessHeadView(entityId);
			if (headView != null) {
				CarriedPlayerViewState.updatePrincessHeadViewRotationFromOffset(entityId, headView.yawDegrees(), headView.pitchDegrees());
				return;
			}
		}

		float tickProgress = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		if (!dragPose || CarryAttachmentRenderState.isRenderingAttachedCarriedEntity()) {
			CarriedPlayerViewState.updateHeadViewRotationFromWorldView(carried, carrier, tickProgress);
			return;
		}
		CarriedPlayerViewState.updateLocalViewRotation(carried, carrier, tickProgress);
	}
}
