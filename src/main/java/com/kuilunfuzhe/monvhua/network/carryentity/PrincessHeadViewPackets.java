package com.kuilunfuzhe.monvhua.network.carryentity;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class PrincessHeadViewPackets {
	private static boolean inputRegistered;
	private static boolean stateRegistered;

	private PrincessHeadViewPackets() {
	}

	public static void registerC2S() {
		if (!inputRegistered) {
			PayloadTypeRegistry.playC2S().register(InputC2S.ID, InputC2S.CODEC);
			inputRegistered = true;
		}
	}

	public static void registerS2C() {
		if (!stateRegistered) {
			PayloadTypeRegistry.playS2C().register(StateS2C.ID, StateS2C.CODEC);
			stateRegistered = true;
		}
	}

	public record InputC2S(int sessionId, float yawDegrees, float pitchDegrees) implements CustomPacketPayload {
		public static final Type<InputC2S> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "princess_head_view_input"));
		public static final StreamCodec<RegistryFriendlyByteBuf, InputC2S> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, InputC2S::sessionId,
				ByteBufCodecs.FLOAT, InputC2S::yawDegrees,
				ByteBufCodecs.FLOAT, InputC2S::pitchDegrees,
				InputC2S::new
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}

	public record StateS2C(int entityId, int carrierId, int sessionId, float yawDegrees, float pitchDegrees) implements CustomPacketPayload {
		public static final Type<StateS2C> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "princess_head_view_state"));
		public static final StreamCodec<RegistryFriendlyByteBuf, StateS2C> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, StateS2C::entityId,
				ByteBufCodecs.VAR_INT, StateS2C::carrierId,
				ByteBufCodecs.VAR_INT, StateS2C::sessionId,
				ByteBufCodecs.FLOAT, StateS2C::yawDegrees,
				ByteBufCodecs.FLOAT, StateS2C::pitchDegrees,
				StateS2C::new
		);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return ID;
		}
	}
}
