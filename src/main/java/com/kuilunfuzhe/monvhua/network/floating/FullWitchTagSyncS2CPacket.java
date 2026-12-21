/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.network.floating;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FullWitchTagSyncS2CPacket(boolean hasFullWitchTag, boolean hasFullWitchFlight, boolean hasFloatingTag) implements CustomPacketPayload {
    public static final Type<FullWitchTagSyncS2CPacket> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "full_witch_tag_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FullWitchTagSyncS2CPacket> CODEC = StreamCodec.ofMember(
            FullWitchTagSyncS2CPacket::write,
            FullWitchTagSyncS2CPacket::new
    );

    private static boolean registered = false;

    private FullWitchTagSyncS2CPacket(RegistryFriendlyByteBuf buf) {
        this(buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(hasFullWitchTag);
        buf.writeBoolean(hasFullWitchFlight);
        buf.writeBoolean(hasFloatingTag);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static void register() {
        if (!registered) {
            PayloadTypeRegistry.playS2C().register(ID, CODEC);
            registered = true;
        }
    }
}*/
