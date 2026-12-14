package com.kuilunfuzhe.monvhua.features.carryentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarryAttachedRenderMathTest {
	private static final float NEUTRAL_YAW = -55.6513F;
	private static final float NEUTRAL_PITCH = 22.4072F;

	@Test
	void legacyWorldViewStillProjectsShortTurnsFromTheRolledCameraFrame() {
		Matrix4f center = cameraCenter(0.0F);
		var neutral = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(0.0F, 0.0F);
		assertEquals(CarryAttachedRenderMath.getCarriedBaseHeadYaw(null), neutral.yawRadians());
		assertEquals(CarryAttachedRenderMath.getCarriedBaseHeadPitch(null), neutral.pitchRadians());

		for (float direction : new float[]{-1.0F, 1.0F}) {
			float yaw = direction * 25.0F;
			float pitch = direction * 15.0F;
			var local = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(-yaw, -pitch);
			var remote = remoteHead(center, yaw, pitch);
			assertEquals(local.yawRadians(), remote.yawRadians(), 0.0005F);
			assertEquals(local.pitchRadians(), remote.pitchRadians(), 0.0005F);
			assertTrue(direction * (neutral.yawRadians() - local.yawRadians()) > radians(10.0F));
			assertTrue(direction * (neutral.pitchRadians() - local.pitchRadians()) > radians(5.0F));
		}
	}

	@Test
	void princessFreeViewOffsetsUseWorldYawAndPitchAroundTheLegacyNeutralView() {
		var neutral = CarryAttachedRenderMath.getWorldViewRotation(cameraCenter(0.0F));
		assertEquals(NEUTRAL_YAW, neutral.yawDegrees(), 0.0001F);
		assertEquals(NEUTRAL_PITCH, neutral.pitchDegrees(), 0.0001F);
		assertEquals(neutral, CarryAttachedRenderMath.applyPrincessViewOffset(neutral, 0.0F, 0.0F));

		var turned = CarryAttachedRenderMath.getWorldViewRotation(cameraCenter(90.0F));
		for (float yawOffset : new float[]{0.0F, -90.0F, 90.0F}) {
			var view = CarryAttachedRenderMath.applyPrincessViewOffset(turned, yawOffset, 0.0F);
			assertEquals(0.0F, Mth.wrapDegrees(view.yawDegrees() - neutral.yawDegrees() - 90.0F - yawOffset), 0.0001F);
			assertEquals(neutral.pitchDegrees(), view.pitchDegrees(), 0.0001F);
		}
		var view = CarryAttachedRenderMath.applyPrincessViewOffset(turned, 0.0F, 30.0F);
		assertEquals(turned.yawDegrees(), view.yawDegrees());
		assertEquals(neutral.pitchDegrees() + 30.0F, view.pitchDegrees(), 0.0001F);
	}

	@Test
	void princessFreeViewContinuesPastRearwardYawAndRecoversFromVerticalPitch() {
		var center = new CarryAttachedRenderMath.WorldViewRotation(NEUTRAL_YAW, NEUTRAL_PITCH);
		float yawBefore = CarriedPlayerViewState.limitPrincessYaw(179.0F);
		float yawAfter = CarriedPlayerViewState.limitPrincessYaw(yawBefore + 20.0F);
		var before = CarryAttachedRenderMath.applyPrincessViewOffset(center, yawBefore, 0.0F);
		var after = CarryAttachedRenderMath.applyPrincessViewOffset(center, yawAfter, 0.0F);
		assertEquals(20.0F, Mth.wrapDegrees(after.yawDegrees() - before.yawDegrees()), 0.0001F);

		float top = CarriedPlayerViewState.limitPrincessPitch(center.pitchDegrees(), -500.0F);
		float bottom = CarriedPlayerViewState.limitPrincessPitch(center.pitchDegrees(), 500.0F);
		assertEquals(-90.0F, CarryAttachedRenderMath.applyPrincessViewOffset(center, yawAfter, top).pitchDegrees(), 0.0001F);
		assertEquals(90.0F, CarryAttachedRenderMath.applyPrincessViewOffset(center, yawAfter, bottom).pitchDegrees(), 0.0001F);
		var recovered = CarryAttachedRenderMath.applyPrincessViewOffset(center, yawAfter, top + 3.0F);
		assertEquals(-87.0F, recovered.pitchDegrees(), 0.0001F);
		assertEquals(after.yawDegrees(), recovered.yawDegrees());
	}

	@Test
	void princessOffsetsTurnTheVisibleHeadWithTheMouseWithinItsExistingLimits() {
		var neutral = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(0.0F, 0.0F);
		var neutralView = renderedHeadView(neutral);
		for (float direction : new float[]{-1.0F, 1.0F}) {
			var turned = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(direction * 25.0F, 0.0F);
			assertTrue(direction * Mth.wrapDegrees(renderedHeadView(turned).yawDegrees() - neutralView.yawDegrees()) > 5.0F);
			var tilted = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(0.0F, direction * 20.0F);
			assertTrue(direction * (renderedHeadView(tilted).pitchDegrees() - neutralView.pitchDegrees()) > 5.0F);
		}
		var sideways = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(90.0F, 0.0F);
		var straightUp = CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(0.0F, -112.4F);
		assertEquals(radians(35.0F), sideways.yawRadians() - neutral.yawRadians(), 0.0001F);
		assertEquals(radians(-30.0F), straightUp.pitchRadians() - neutral.pitchRadians(), 0.0001F);
		assertHeadChangeBelow(CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(179.9F, 0.0F),
				CarryAttachedRenderMath.getPrincessHeadRotationForViewOffset(-179.9F, 0.0F), 0.2F);
	}

	@Test
	void headStaysContinuousForTheTwoFrameDelayAndSnapBack() {
		float[] turns = {0, 15, 30, 40, 45, 50, 60, 60, 60, 45, 30, 0, -30, -45, -60, -60, -60, 0, 0, 0};
		var previous = remoteHead(cameraCenter(0.0F), 0.0F, 0.0F);
		for (int frame = 1; frame < turns.length; frame++) {
			float viewYaw = NEUTRAL_YAW + turns[Math.max(0, frame - 2)];
			var head = CarryAttachedRenderMath.getPrincessHeadRotationForWorldView(cameraCenter(turns[frame]), viewYaw, NEUTRAL_PITCH);
			assertHeadChangeBelow(previous, head, 40.0F);
			previous = head;
		}
	}

	@Test
	void threeStepWorldYawInterpolationDoesNotFlipTheHeadAsTheCarrierReverses() {
		float[] turns = {0, 25, 50, 75, 100, 125, 150, 175, -160, 175, 150, 125, 100, 75, 50, 25, 0};
		float viewYaw = NEUTRAL_YAW;
		var previous = remoteHead(cameraCenter(0.0F), 0.0F, 0.0F);
		for (int tick = 1; tick < turns.length; tick++) {
			viewYaw = Mth.rotLerp(1.0F / 3.0F, viewYaw, NEUTRAL_YAW + turns[tick]);
			var head = CarryAttachedRenderMath.getPrincessHeadRotationForWorldView(cameraCenter(turns[tick]), viewYaw, NEUTRAL_PITCH);
			assertHeadChangeBelow(previous, head, 30.0F);
			previous = head;
		}
	}

	@Test
	void verticalViewAndRearwardYawHaveNoHeadAngleDiscontinuity() {
		Matrix4f center = cameraCenter(0.0F);
		assertHeadChangeBelow(remoteHead(center, 39.356F, 6.340F), remoteHead(center, 39.376F, 6.340F), 0.1F);
		assertHeadChangeBelow(remoteHead(center, 179.9F, 0.0F), remoteHead(center, -179.9F, 0.0F), 0.2F);
		assertHeadChangeBelow(remoteHead(center, 12.0F, 89.9F), remoteHead(center, 12.0F, 90.1F), 0.2F);
	}

	@Test
	void animalAttachmentPlacesSmallAndLargeTorsosAcrossTheArms() {
		for (float carrierScale : new float[]{0.75F, 1.0F, 1.5F}) {
			for (float animalScale : new float[]{0.5F, 1.0F, 1.7F}) {
				float height = 1.4F * animalScale;
				float width = 0.9F * animalScale;
				PoseStack matrices = new PoseStack();
				matrices.mulPose(Axis.YP.rotationDegrees(180.0F));
				CarryAttachedRenderMath.applyAnimalAttachment(matrices, carrierScale, width, height);
				var torso = CarryAttachedRenderMath.transformLocalPoint(matrices, 0.0F, height * 0.65F, 0.0F);
				assertEquals(0.0, torso.x, 0.0001);
				assertEquals(Math.max(1.28F * carrierScale, height * 0.65F), torso.y, 0.0001);
				assertTrue(torso.z - width * 0.25F > 0.0);

				// Vanilla zero-yaw living model transform keeps the animal's back facing upward.
				CarryAttachedRenderMath.applyCarriedPlayerRenderModelTransform(matrices, 1.0F);
				Vector3f up = matrices.last().pose().transformDirection(0.0F, -1.0F, 0.0F, new Vector3f());
				Vector3f forward = matrices.last().pose().transformDirection(0.0F, 0.0F, -1.0F, new Vector3f());
				assertEquals(1.0F, up.y, 0.0001F);
				assertEquals(1.0F, Math.abs(forward.x), 0.0001F);
				assertEquals(0.0F, forward.y, 0.0001F);
			}
		}
	}

	private static Matrix4f cameraCenter(float bodyYaw) {
		PoseStack matrices = new PoseStack();
		matrices.translate(8.0F, 64.0F, -4.0F);
		matrices.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
		CarryAttachedRenderMath.applyAttachedTransform(matrices);
		CarryAttachedRenderMath.applyCarriedModelHorizontalTransform(matrices, 1.0F);
		matrices.mulPose(new Quaternionf().rotationZYX(
				CarryAttachedRenderMath.getCarriedBaseHeadRoll(null),
				CarryAttachedRenderMath.getCarriedBaseHeadYaw(null),
				CarryAttachedRenderMath.getCarriedBaseHeadPitch(null)));
		return matrices.last().pose();
	}

	private static CarryAttachedRenderMath.HeadModelRotation remoteHead(Matrix4f center, float localYaw, float localPitch) {
		Vector3f ray = new Vector3f(0.0F, 0.0F, -1.0F);
		new Matrix4f(center).rotateY(radians(localYaw)).rotateX(radians(localPitch)).transformDirection(ray);
		float worldYaw = (float) Math.toDegrees(Math.atan2(-ray.x, ray.z));
		float worldPitch = (float) Math.toDegrees(Math.atan2(-ray.y, Math.hypot(ray.x, ray.z)));
		return CarryAttachedRenderMath.getPrincessHeadRotationForWorldView(center, worldYaw, worldPitch);
	}

	private static CarryAttachedRenderMath.WorldViewRotation renderedHeadView(CarryAttachedRenderMath.HeadModelRotation head) {
		PoseStack matrices = new PoseStack();
		matrices.mulPose(Axis.YP.rotationDegrees(180.0F));
		CarryAttachedRenderMath.applyAttachedTransform(matrices);
		CarryAttachedRenderMath.applyCarriedPlayerRenderModelTransform(matrices, 1.0F);
		CarryAttachedRenderMath.applyCarriedModelHorizontalTransform(matrices, 1.0F);
		matrices.mulPose(new Quaternionf().rotationZYX(CarryAttachedRenderMath.getCarriedBaseHeadRoll(null), head.yawRadians(), head.pitchRadians()));
		return CarryAttachedRenderMath.getWorldViewRotation(matrices.last().pose());
	}

	private static void assertHeadChangeBelow(CarryAttachedRenderMath.HeadModelRotation from,
			CarryAttachedRenderMath.HeadModelRotation to, float degrees) {
		float roll = CarryAttachedRenderMath.getCarriedBaseHeadRoll(null);
		Quaternionf oldRotation = new Quaternionf().rotationZYX(roll, from.yawRadians(), from.pitchRadians());
		Quaternionf newRotation = new Quaternionf().rotationZYX(roll, to.yawRadians(), to.pitchRadians());
		float change = (float) Math.toDegrees(oldRotation.difference(newRotation).angle());
		assertTrue(change < degrees, "Head moved " + change + " degrees in one frame");
	}

	private static float radians(float degrees) {
		return (float) Math.toRadians(degrees);
	}
}
