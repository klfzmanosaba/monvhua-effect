package com.kuilunfuzhe.monvhua.features.carryentity;

import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.InputC2S;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets.StateS2C;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PrincessHeadViewTest {
	@Test
	void bothPayloadsPreserveSessionAndOffsets() {
		var input = new InputC2S(71, -179.75F, 110.25F);
		var state = new StateS2C(200, 401, input.sessionId(), input.yawDegrees(), input.pitchDegrees());
		var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
		try {
			InputC2S.CODEC.encode(buffer, input);
			assertEquals(input, InputC2S.CODEC.decode(buffer));
			StateS2C.CODEC.encode(buffer, state);
			assertEquals(state, StateS2C.CODEC.decode(buffer));
			assertEquals(0, buffer.readableBytes());
		} finally {
			buffer.release();
		}
	}

	@Test
	void usesLatestInputPerTickAndRetainsLastPublishedOffsets() {
		PrincessHeadView view = new PrincessHeadView(2, 1, 7);
		assertEquals(new StateS2C(2, 1, 7, 0.0F, 0.0F), view.current());
		view.receive(new InputC2S(7, 15.0F, -30.0F));
		view.receive(new InputC2S(7, 45.0F, -110.0F));
		StateS2C last = new StateS2C(2, 1, 7, 45.0F, -110.0F);
		assertEquals(last, view.commit());
		assertNull(view.commit());
		view.receive(new InputC2S(7, 45.0F, -110.0F));
		assertNull(view.commit());
		assertEquals(last, view.current());
	}

	@Test
	void ignoresInvalidAnglesAndOldSessionsWithoutOverwritingValidInput() {
		PrincessHeadView view = new PrincessHeadView(2, 1, 8);
		view.receive(new InputC2S(8, -180.0F, 180.0F));
		view.receive(new InputC2S(7, 30.0F, 20.0F));
		view.receive(new InputC2S(8, Float.NaN, 10.0F));
		view.receive(new InputC2S(8, -25.0F, Float.NEGATIVE_INFINITY));
		view.receive(new InputC2S(8, 180.0F, 0.0F));
		view.receive(new InputC2S(8, 0.0F, 180.1F));
		assertEquals(new StateS2C(2, 1, 8, -180.0F, 180.0F), view.commit());

		PrincessHeadView nextCarry = new PrincessHeadView(2, 1, 9);
		nextCarry.receive(new InputC2S(8, -180.0F, 180.0F));
		assertNull(nextCarry.commit());
		assertEquals(new StateS2C(2, 1, 9, 0.0F, 0.0F), nextCarry.current());
	}
}
