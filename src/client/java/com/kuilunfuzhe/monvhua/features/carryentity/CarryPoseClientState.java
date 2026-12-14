package com.kuilunfuzhe.monvhua.features.carryentity;

import com.kuilunfuzhe.monvhua.network.SafeClientNetworking;
import com.kuilunfuzhe.monvhua.network.carryentity.CarryPoseSyncS2CPacket;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.InputC2S;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.StateS2C;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

public final class CarryPoseClientState {
	private static final Map<Integer, PoseData> POSES = new ConcurrentHashMap<>();
	private static final Map<Integer, StateS2C> PRINCESS_HEAD_VIEWS = new ConcurrentHashMap<>();
	private static InputC2S lastSentPrincessHeadView;

	private CarryPoseClientState() {
	}

	public static void apply(CarryPoseSyncS2CPacket packet) {
		if (packet.pose() == CarryPoseSyncS2CPacket.POSE_NONE) {
			POSES.remove(packet.entityId());
			PRINCESS_HEAD_VIEWS.remove(packet.entityId());
			CarriedPlayerViewState.resetIfCarriedEntity(packet.entityId());
			return;
		}
		PoseData next = new PoseData(packet.pose(), packet.partnerId());
		PoseData previous = POSES.put(packet.entityId(), next);
		if (!next.equals(previous) && (isPrincessPose(next) || isPrincessPose(previous))) {
			PRINCESS_HEAD_VIEWS.remove(packet.entityId());
			CarriedPlayerViewState.resetIfCarriedEntity(packet.entityId());
		}
	}

	public static void apply(StateS2C packet) {
		PoseData pose = POSES.get(packet.entityId());
		if (isPrincessPose(pose) && pose.partnerId == packet.carrierId()) {
			PRINCESS_HEAD_VIEWS.put(packet.entityId(), packet);
		}
	}

	public static StateS2C getPrincessHeadView(int entityId) {
		return PRINCESS_HEAD_VIEWS.get(entityId);
	}

	public static void tickPrincessHeadView(Minecraft client) {
		if (client.player == null || CarryPoseTuning.CARRIED_FIXED_VIEW_ENABLED) {
			return;
		}
		StateS2C state = getPrincessHeadView(client.player.getId());
		if (state == null) {
			return;
		}
		InputC2S lastSent = lastSentPrincessHeadView;
		boolean sameSession = lastSent != null && lastSent.sessionId() == state.sessionId();
		float previousYaw = sameSession ? lastSent.yawDegrees() : state.yawDegrees();
		float previousPitch = sameSession ? lastSent.pitchDegrees() : state.pitchDegrees();
		float yaw = CarriedPlayerViewState.getLocalViewYawDegrees();
		float pitch = CarriedPlayerViewState.getLocalViewPitchDegrees();
		if (yaw != previousYaw || pitch != previousPitch) {
			InputC2S packet = new InputC2S(state.sessionId(), yaw, pitch);
			if (SafeClientNetworking.send(packet)) {
				lastSentPrincessHeadView = packet;
			}
		}
	}

	private static boolean isPrincessPose(PoseData data) {
		return data != null && data.pose == CarryPoseSyncS2CPacket.POSE_CARRIED;
	}

	public static void clear() {
		POSES.clear();
		PRINCESS_HEAD_VIEWS.clear();
		lastSentPrincessHeadView = null;
		CarriedPlayerViewState.reset();
	}

	public static boolean isCarrier(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null && data.pose == CarryPoseSyncS2CPacket.POSE_CARRIER;
	}

	public static boolean isAnyCarrier(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null && (data.pose == CarryPoseSyncS2CPacket.POSE_CARRIER || data.pose == CarryPoseSyncS2CPacket.POSE_BUCKET_CARRIER);
	}

	public static boolean isBucketCarrier(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null && data.pose == CarryPoseSyncS2CPacket.POSE_BUCKET_CARRIER;
	}

	/** Returns the synchronized hold or drag state of an entity in the current client world. */
	public static boolean isCarried(Entity entity) {
		return entity.level() == Minecraft.getInstance().level && isCarried(entity.getId());
	}

	public static boolean isCarried(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null && (data.pose == CarryPoseSyncS2CPacket.POSE_CARRIED
				|| data.pose == CarryPoseSyncS2CPacket.POSE_CARRIED_DRAG);
	}

	public static boolean isDragCarried(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null && data.pose == CarryPoseSyncS2CPacket.POSE_CARRIED_DRAG;
	}

	public static int getCarrierId(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null ? data.partnerId : -1;
	}

	public static int getPartnerId(int entityId) {
		PoseData data = POSES.get(entityId);
		return data != null ? data.partnerId : -1;
	}

	public record PoseData(int pose, int partnerId) {
	}
}
