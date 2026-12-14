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
	void shortTurnsMatchBetweenLocalViewAndWorldViewInTheRolledCameraFrame() {
		Matrix4f center = cameraCenter(0.0F);
		var neutral = CarryAttachedRenderMath.getPrincessHeadRotationForLocalView(0.0F, 0.0F);
		assertEquals(CarryAttachedRenderMath.getCarriedBaseHeadYaw(null), neutral.yawRadians());
		assertEquals(CarryAttachedRenderMath.getCarriedBaseHeadPitch(null), neutral.pitchRadians());

		for (float direction : new float[]{-1.0F, 1.0F}) {
			float yaw = direction * 25.0F;
			float pitch = direction * 15.0F;
			var local = CarryAttachedRenderMath.getPrincessHeadRotationForLocalView(yaw, pitch);
			var remote = remoteHead(center, yaw, pitch);
			assertEquals(local.yawRadians(), remote.yawRadians(), 0.0005F);
			assertEquals(local.pitchRadians(), remote.pitchRadians(), 0.0005F);
			assertTrue(direction * (neutral.yawRadians() - local.yawRadians()) > radians(10.0F));
			assertTrue(direction * (neutral.pitchRadians() - local.pitchRadians()) > radians(5.0F));
		}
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
