package com.kuilunfuzhe.monvhua.mixin.carrymodelpose;

import com.kuilunfuzhe.monvhua.features.carryentity.CarriedPlayerViewState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachedRenderMath;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseClientState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CarriedPlayerCameraMixin {
	@Shadow
	protected abstract void setPosition(Vec3 pos);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "setup", at = @At("RETURN"))
	private void monvhua$moveCarriedPlayerCameraToAttachedHead(BlockGetter area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (thirdPerson || client.level == null || client.player == null || focusedEntity != client.player || !CarryPoseClientState.isCarried(focusedEntity.getId())) {
			return;
		}

		int carrierId = CarryPoseClientState.getPartnerId(focusedEntity.getId());
		if (carrierId < 0) {
			return;
		}

		Entity carrier = client.level.getEntity(carrierId);
		if (carrier == null) {
			return;
		}

		CarriedPlayerViewState.updateLocalViewRotation(focusedEntity, carrier, tickProgress);
		setPosition(CarryAttachedRenderMath.getCarriedCameraHeadWorldPos(carrier, focusedEntity, tickProgress));
		setRotation(focusedEntity.getYRot(), focusedEntity.getXRot());
	}
}
