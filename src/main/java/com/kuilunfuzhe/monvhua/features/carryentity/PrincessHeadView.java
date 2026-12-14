package com.kuilunfuzhe.monvhua.features.carryentity;

import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.InputC2S;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.StateS2C;

final class PrincessHeadView {
	private StateS2C current;
	private InputC2S pending;

	PrincessHeadView(int entityId, int carrierId, int sessionId) {
		current = new StateS2C(entityId, carrierId, sessionId, 0.0F, 0.0F);
	}

	StateS2C current() {
		return current;
	}

	void receive(InputC2S packet) {
		float yaw = packet.yawDegrees();
		float pitch = packet.pitchDegrees();
		// Relative pitch can span the distance between two world pitches in [-90, 90].
		if (packet.sessionId() == current.sessionId() && yaw >= -180.0F && yaw < 180.0F
				&& pitch >= -180.0F && pitch <= 180.0F) {
			pending = packet;
		}
	}

	StateS2C commit() {
		InputC2S latest = pending;
		pending = null;
		if (latest == null || (latest.yawDegrees() == current.yawDegrees() && latest.pitchDegrees() == current.pitchDegrees())) {
			return null;
		}
		current = new StateS2C(current.entityId(), current.carrierId(), current.sessionId(), latest.yawDegrees(), latest.pitchDegrees());
		return current;
	}
}
