package com.kuilunfuzhe.monvhua.mixin.carrymodelpose;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachedRenderMath;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryAttachmentRenderState;
import com.kuilunfuzhe.monvhua.features.carryentity.CarriedPlayerPoseRenderer;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryDragSkeletalRenderer;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryPoseClientState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class FirstPersonCarrierAttachedEntityRenderMixin {
	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void monvhua$renderAttachedCarriedEntities(
			GraphicsResourceAllocator allocator,
			DeltaTracker tickCounter,
			boolean renderBlockOutline,
			Camera camera,
			Matrix4f positionMatrix,
			Matrix4f projectionMatrix,
			GpuBufferSlice fog,
			Vector4f fogColor,
			boolean shouldRenderSky,
			CallbackInfo ci
	) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}

		float tickProgress = tickCounter.getGameTimeDeltaPartialTick(true);
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		MultiBufferSource.BufferSource vertexConsumers = client.renderBuffers().bufferSource();

		for (Entity carrier : client.level.entitiesForRendering()) {
			monvhua$renderAttachedCarriedEntity(client, dispatcher, vertexConsumers, carrier, tickProgress, camera, positionMatrix);
		}

		vertexConsumers.endBatch();
	}

	private static void monvhua$renderAttachedCarriedEntity(Minecraft client, EntityRenderDispatcher dispatcher, MultiBufferSource.BufferSource vertexConsumers, Entity carrier, float tickProgress, Camera camera, Matrix4f positionMatrix) {
		if (!monvhua$shouldRenderInWorldTail(client, carrier)) {
			return;
		}
		if (!CarryPoseClientState.isCarrier(carrier.getId())) {
			return;
		}

		int carriedId = CarryPoseClientState.getPartnerId(carrier.getId());
		if (carriedId < 0) {
			return;
		}

		Entity carried = client.level.getEntity(carriedId);
		if (carried == null) {
			return;
		}

		boolean firstPersonSelfCarried = client.player == carried && client.options.getCameraType().isFirstPerson();

		PoseStack matrices = CarryAttachedRenderMath.createAttachedViewMatrix(carrier, carried, tickProgress, camera.getPosition(), positionMatrix);
		int light = LevelRenderer.getLightColor(client.level, carried.blockPosition());

		if (firstPersonSelfCarried) {
			CarryAttachmentRenderState.beginFirstPersonSelfCarriedEntityRender(carried.getId());
		} else {
			CarryAttachmentRenderState.beginAttachedCarriedEntityRender(carried);
		}
		try {
			if (!CarryDragSkeletalRenderer.renderIfDragCarried(carried, matrices, vertexConsumers, light, firstPersonSelfCarried)
					&& !CarriedPlayerPoseRenderer.render(dispatcher, carried, tickProgress, matrices, vertexConsumers, light, firstPersonSelfCarried)) {
				dispatcher.render(carried, 0.0D, 0.0D, 0.0D, tickProgress, matrices, vertexConsumers, light);
			}
		} finally {
			if (firstPersonSelfCarried) {
				CarryAttachmentRenderState.endFirstPersonSelfCarriedEntityRender();
			} else {
				CarryAttachmentRenderState.endAttachedCarriedEntityRender();
			}
		}
	}

	private static boolean monvhua$shouldRenderInWorldTail(Minecraft client, Entity carrier) {
		if (client.player == null) {
			return false;
		}
		return CarryPoseClientState.isCarrier(carrier.getId());
	}
}
