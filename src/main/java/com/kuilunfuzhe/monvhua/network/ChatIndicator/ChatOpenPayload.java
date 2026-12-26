package com.kuilunfuzhe.monvhua.network.ChatIndicator;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ChatOpenPayload() implements CustomPacketPayload {
    // Type 只需要一个 ResourceLocation
    public static final CustomPacketPayload.Type<ChatOpenPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "chat_open"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChatOpenPayload> CODEC =
            StreamCodec.unit(new ChatOpenPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
