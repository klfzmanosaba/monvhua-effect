package com.kuilunfuzhe.monvhua.mixin.carrymodelpose;

import com.kuilunfuzhe.monvhua.features.carryentity.CarriedPlayerViewState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class CarriedPlayerLookClampMixin {
	@Unique
	private static boolean monvhua$capturedCarriedLook;
	@Unique
	private static float monvhua$capturedYaw;
	@Unique
	private static float monvhua$capturedPitch;

	@Inject(method = "turn", at = @At("HEAD"))
	private void monvhua$captureCarriedPlayerLook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		monvhua$capturedCarriedLook = monvhua$isLocalCarriedPlayer(self);
		if (!monvhua$capturedCarriedLook) {
			return;
		}

		monvhua$capturedYaw = self.getYRot();
		monvhua$capturedPitch = self.getXRot();
	}

	@Inject(method = "turn", at = @At("RETURN"))
	private void monvhua$applyCarriedPlayerLocalLook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (!monvhua$capturedCarriedLook || !monvhua$isLocalCarriedPlayer(self)) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		Entity carrier = monvhua$getCarrier(client, self);
		if (carrier == null) {
			return;
		}

		// Match Entity.turn's conversion before its pitch clamp can discard any input.
		float yawDelta = (float) cursorDeltaX * 0.15F;
		float pitchDelta = (float) cursorDeltaY * 0.15F;
		if (CarryPoseClientState.isDragCarried(self.getId())) {
			yawDelta = Mth.wrapDegrees(self.getYRot() - monvhua$capturedYaw);
			pitchDelta = self.getXRot() - monvhua$capturedPitch;
		}
		float tickProgress = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		CarriedPlayerViewState.changeLocalViewRotation(self, carrier, tickProgress, yawDelta, pitchDelta);
	}

	@Unique
	private static boolean monvhua$isLocalCarriedPlayer(Entity self) {
		Minecraft client = Minecraft.getInstance();
		return client.level != null && client.player != null && self == client.player && CarryPoseClientState.isCarried(self.getId());
	}

	@Unique
	private static Entity monvhua$getCarrier(Minecraft client, Entity self) {
		if (client.level == null) {
			return null;
		}

		int carrierId = CarryPoseClientState.getPartnerId(self.getId());
		return carrierId >= 0 ? client.level.getEntity(carrierId) : null;
	}
}
