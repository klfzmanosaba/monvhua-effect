package com.kuilunfuzhe.monvhua.features.carryentity;

import net.minecraft.world.entity.Entity;

public final class CarryAttachmentRenderState {
	private static int attachedRenderDepth;
	private static int firstPersonSelfCarriedRenderDepth;
	private static int attachedCarriedEntityId = -1;
	private static boolean renderingAnimalAttachment;

	private CarryAttachmentRenderState() {
	}

	public static boolean isRenderingAttachedCarriedEntity() {
		return attachedRenderDepth > 0;
	}

	public static boolean isRenderingFirstPersonSelfCarriedEntity() {
		return firstPersonSelfCarriedRenderDepth > 0;
	}

	public static int getRenderingAttachedCarriedEntityId() {
		return attachedCarriedEntityId;
	}

	public static boolean isRenderingAnimalAttachment() {
		return renderingAnimalAttachment;
	}

	public static void beginAttachedCarriedEntityRender() {
		beginAttachedCarriedEntityRender(-1);
	}

	public static void beginAttachedCarriedEntityRender(int carriedEntityId) {
		beginAttachedCarriedEntityRender(carriedEntityId, false);
	}

	public static void beginAttachedCarriedEntityRender(Entity carried) {
		beginAttachedCarriedEntityRender(carried.getId(), CarryAttachedRenderMath.usesAnimalAttachment(carried));
	}

	private static void beginAttachedCarriedEntityRender(int carriedEntityId, boolean animalAttachment) {
		if (attachedRenderDepth == 0) {
			attachedCarriedEntityId = carriedEntityId;
			renderingAnimalAttachment = animalAttachment;
		}
		attachedRenderDepth++;
	}

	public static void beginFirstPersonSelfCarriedEntityRender() {
		beginFirstPersonSelfCarriedEntityRender(-1);
	}

	public static void beginFirstPersonSelfCarriedEntityRender(int carriedEntityId) {
		beginAttachedCarriedEntityRender(carriedEntityId);
		firstPersonSelfCarriedRenderDepth++;
	}

	public static void endAttachedCarriedEntityRender() {
		if (attachedRenderDepth > 0) {
			attachedRenderDepth--;
		}
		if (attachedRenderDepth == 0) {
			attachedCarriedEntityId = -1;
			renderingAnimalAttachment = false;
		}
	}

	public static void endFirstPersonSelfCarriedEntityRender() {
		if (firstPersonSelfCarriedRenderDepth > 0) {
			firstPersonSelfCarriedRenderDepth--;
		}
		endAttachedCarriedEntityRender();
	}
}
