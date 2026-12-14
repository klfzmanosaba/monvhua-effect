package com.kuilunfuzhe.monvhua.features.carryentity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class CarriedPlayerViewState {
	private static int localCarriedEntityId = -1;
	private static int localCarrierEntityId = -1;
	private static boolean localInitialized;
	private static float localViewYawDegrees;
	private static float localViewPitchDegrees;

	private static int headCarriedEntityId = -1;
	private static boolean headInitialized;
	private static float headYawRadians;
	private static float headPitchRadians;

	private CarriedPlayerViewState() {
	}

	/**
	 * Refreshes the carried player's world view as the carrier turns, without adding any mouse input.
	 */
	public static void updateLocalViewRotation(Entity carried, Entity carrier, float tickProgress) {
		changeLocalViewRotation(carried, carrier, tickProgress, 0.0F, 0.0F);
	}

	public static void changeLocalViewRotation(Entity carried, Entity carrier, float tickProgress, float yawDeltaDegrees, float pitchDeltaDegrees) {
		ensureLocalInitialized(carried, carrier);
		boolean fixedView = CarryPoseTuning.CARRIED_FIXED_VIEW_ENABLED;
		boolean dragPose = CarryPoseClientState.isDragCarried(carried.getId());
		if (!fixedView && !dragPose) {
			CarryAttachedRenderMath.WorldViewRotation center = CarryAttachedRenderMath.getPrincessViewCenterRotation(carrier, carried, tickProgress);
			localViewYawDegrees = limitPrincessYaw(localViewYawDegrees + yawDeltaDegrees);
			localViewPitchDegrees = limitPrincessPitch(center.pitchDegrees(), localViewPitchDegrees + pitchDeltaDegrees);
			CarryAttachedRenderMath.WorldViewRotation world = CarryAttachedRenderMath.applyPrincessViewOffset(center, localViewYawDegrees, localViewPitchDegrees);
			setEntityViewRotation(carried, world.yawDegrees(), world.pitchDegrees());
			updatePrincessHeadViewRotationFromOffset(carried.getId(), localViewYawDegrees, localViewPitchDegrees);
			return;
		}

		if (fixedView) {
			localViewYawDegrees = CarryPoseTuning.CARRIED_FIXED_VIEW_LOCAL_YAW_DEGREES;
			localViewPitchDegrees = CarryPoseTuning.CARRIED_FIXED_VIEW_LOCAL_PITCH_DEGREES;
		} else {
			localViewYawDegrees = Mth.clamp(
					localViewYawDegrees - yawDeltaDegrees,
					-CarryPoseTuning.CARRIED_VIEW_YAW_LIMIT_DEGREES,
					CarryPoseTuning.CARRIED_VIEW_YAW_LIMIT_DEGREES);
			localViewPitchDegrees = Mth.clamp(
					localViewPitchDegrees - pitchDeltaDegrees,
					-CarryPoseTuning.CARRIED_VIEW_PITCH_UP_LIMIT_DEGREES,
					CarryPoseTuning.CARRIED_VIEW_PITCH_DOWN_LIMIT_DEGREES);
		}
		CarryAttachedRenderMath.WorldViewRotation world = CarryAttachedRenderMath.getCarriedLocalViewWorldRotation(
				carrier, carried, tickProgress, localViewYawDegrees, localViewPitchDegrees);
		setEntityViewRotation(carried, world.yawDegrees(), world.pitchDegrees());
		if (fixedView) {
			clearHeadViewRotation(carried.getId());
		} else {
			updateDragHeadViewRotation(carried.getId(), localViewYawDegrees, localViewPitchDegrees);
		}
	}

	static float limitPrincessYaw(float yawDegrees) {
		float limit = CarryPoseTuning.CARRIED_VIEW_YAW_LIMIT_DEGREES;
		return limit >= 180.0F ? Mth.wrapDegrees(yawDegrees) : Mth.clamp(yawDegrees, -limit, limit);
	}

	static float limitPrincessPitch(float centerPitchDegrees, float pitchDegrees) {
		float lower = -90.0F - centerPitchDegrees;
		float upper = 90.0F - centerPitchDegrees;
		if (CarryPoseTuning.CARRIED_VIEW_PITCH_UP_LIMIT_DEGREES < 90.0F) {
			lower = Math.max(lower, -CarryPoseTuning.CARRIED_VIEW_PITCH_UP_LIMIT_DEGREES);
		}
		if (CarryPoseTuning.CARRIED_VIEW_PITCH_DOWN_LIMIT_DEGREES < 90.0F) {
			upper = Math.min(upper, CarryPoseTuning.CARRIED_VIEW_PITCH_DOWN_LIMIT_DEGREES);
		}
		return Mth.clamp(pitchDegrees, lower, upper);
	}

	public static void updateHeadViewRotationFromWorldView(Entity carried, Entity carrier, float tickProgress) {
		if (CarryPoseTuning.CARRIED_FIXED_VIEW_ENABLED) {
			clearHeadViewRotation(carried.getId());
			return;
		}
		setHeadViewRotation(carried.getId(), CarryAttachedRenderMath.getCarriedHeadModelRotationForWorldView(
				carrier, carried, tickProgress, carried.getYRot(), carried.getXRot()));
	}

	static void updatePrincessHeadViewRotationFromLocalView(Entity carried, Entity carrier) {
		ensureLocalInitialized(carried, carrier);
		updatePrincessHeadViewRotationFromOffset(carried.getId(), localViewYawDegrees, localViewPitchDegrees);
	}

	public static void updatePrincessHeadViewRotationFromOffset(int entityId, float yawDegrees, float pitchDegrees) {
		if (CarryPoseTuning.CARRIED_FIXED_VIEW_ENABLED) {
			clearHeadViewRotation(entityId);
			return;
		}
		setHeadViewRotation(entityId, CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(yawDegrees, pitchDegrees));
	}

	private static void ensureLocalInitialized(Entity carried, Entity carrier) {
		if (localInitialized && localCarriedEntityId == carried.getId() && localCarrierEntityId == carrier.getId()) {
			return;
		}

		localInitialized = true;
		localCarriedEntityId = carried.getId();
		localCarrierEntityId = carrier.getId();
		localViewYawDegrees = 0.0F;
		localViewPitchDegrees = 0.0F;
	}

	private static void clearHeadViewRotation(int entityId) {
		if (headInitialized && headCarriedEntityId == entityId) {
			headInitialized = false;
			headCarriedEntityId = -1;
			headYawRadians = 0.0F;
			headPitchRadians = 0.0F;
		}
	}

	private static void setEntityViewRotation(Entity carried, float yawDegrees, float pitchDegrees) {
		carried.setYRot(yawDegrees);
		carried.setXRot(pitchDegrees);
		carried.yRotO = yawDegrees;
		carried.xRotO = pitchDegrees;
	}

	private static void setHeadViewRotation(int entityId, CarryAttachedRenderMath.HeadModelRotation headRotation) {
		headInitialized = true;
		headCarriedEntityId = entityId;
		headYawRadians = headRotation.yawRadians();
		headPitchRadians = headRotation.pitchRadians();
	}

	private static void updateDragHeadViewRotation(int entityId, float headLocalYawDegrees, float headLocalPitchDegrees) {
		float yaw = CarryPoseTuning.DRAG_HEAD_YAW + (float) Math.toRadians(headLocalYawDegrees * CarryPoseTuning.CARRIED_HEAD_VIEW_YAW_SCALE * CarryPoseTuning.CARRIED_HEAD_VIEW_YAW_DIRECTION);
		float pitch = CarryPoseTuning.DRAG_HEAD_PITCH + (float) Math.toRadians(headLocalPitchDegrees * CarryPoseTuning.CARRIED_HEAD_VIEW_PITCH_SCALE * CarryPoseTuning.CARRIED_HEAD_VIEW_PITCH_DIRECTION);
		setHeadViewRotation(entityId, new CarryAttachedRenderMath.HeadModelRotation(yaw, pitch));
	}

	public static boolean shouldApplyHeadViewRotation(int entityId) {
		return headInitialized && headCarriedEntityId == entityId;
	}

	public static float getHeadYawRadians() {
		return headYawRadians;
	}

	public static float getHeadPitchRadians() {
		return headPitchRadians;
	}

	public static float getLocalViewYawDegrees() {
		return localViewYawDegrees;
	}

	public static float getLocalViewPitchDegrees() {
		return localViewPitchDegrees;
	}

	public static void resetIfCarriedEntity(int entityId) {
		if (localInitialized && localCarriedEntityId == entityId) {
			localInitialized = false;
			localCarriedEntityId = -1;
			localCarrierEntityId = -1;
			localViewYawDegrees = 0.0F;
			localViewPitchDegrees = 0.0F;
		}
		if (headInitialized && headCarriedEntityId == entityId) {
			headInitialized = false;
			headCarriedEntityId = -1;
			headYawRadians = 0.0F;
			headPitchRadians = 0.0F;
		}
	}

	public static void reset() {
		localInitialized = false;
		localCarriedEntityId = -1;
		localCarrierEntityId = -1;
		localViewYawDegrees = 0.0F;
		localViewPitchDegrees = 0.0F;
		headInitialized = false;
		headCarriedEntityId = -1;
		headYawRadians = 0.0F;
		headPitchRadians = 0.0F;
	}
}
