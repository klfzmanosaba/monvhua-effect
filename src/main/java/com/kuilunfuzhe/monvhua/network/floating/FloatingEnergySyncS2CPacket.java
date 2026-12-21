/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.network.floating;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record FloatingEnergySyncS2CPacket(double currentEnergy, double maxEnergy, boolean hasFloatingTag, boolean floatingActive) implements CustomPacketPayload {
    public static final Type<FloatingEnergySyncS2CPacket> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "floating_energy_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FloatingEnergySyncS2CPacket> CODEC = StreamCodec.ofMember(
            FloatingEnergySyncS2CPacket::write,
            FloatingEnergySyncS2CPacket::new
    );

    private static boolean registered = false;

    private FloatingEnergySyncS2CPacket(RegistryFriendlyByteBuf buf) {
        this(buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readBoolean());
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(currentEnergy);
        buf.writeDouble(maxEnergy);
        buf.writeBoolean(hasFloatingTag);
        buf.writeBoolean(floatingActive);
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
}
*/
