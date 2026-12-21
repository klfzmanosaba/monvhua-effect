/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.network.floating;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class FloatingPackets {
    private FloatingPackets() {
    }

    public static void registerS2C() {
        ConfigS2C.register();
    }

    public static void registerC2S() {
        ToggleC2S.register();
        RequestConfigC2S.register();
        UpdateConfigC2S.register();
    }

    public record ToggleC2S(boolean active) implements CustomPacketPayload {
        public static final Type<ToggleC2S> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "floating_toggle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToggleC2S> CODEC = StreamCodec.ofMember(ToggleC2S::write, ToggleC2S::new);
        private static boolean registered = false;

        private ToggleC2S(RegistryFriendlyByteBuf buf) {
            this(buf.readBoolean());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(active);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }

        public static void register() {
            if (!registered) {
                PayloadTypeRegistry.playC2S().register(ID, CODEC);
                registered = true;
            }
        }
    }

    public record ConfigS2C(String json) implements CustomPacketPayload {
        public static final Type<ConfigS2C> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "floating_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ConfigS2C> CODEC = StreamCodec.ofMember(ConfigS2C::write, ConfigS2C::new);
        private static boolean registered = false;

        private ConfigS2C(RegistryFriendlyByteBuf buf) {
            this(buf.readUtf());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(json);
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

    public record RequestConfigC2S() implements CustomPacketPayload {
        public static final Type<RequestConfigC2S> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "request_floating_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestConfigC2S> CODEC = StreamCodec.unit(new RequestConfigC2S());
        private static boolean registered = false;

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }

        public static void register() {
            if (!registered) {
                PayloadTypeRegistry.playC2S().register(ID, CODEC);
                registered = true;
            }
        }
    }

    public record UpdateConfigC2S(String json) implements CustomPacketPayload {
        public static final Type<UpdateConfigC2S> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("monvhua", "update_floating_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateConfigC2S> CODEC = StreamCodec.ofMember(UpdateConfigC2S::write, UpdateConfigC2S::new);
        private static boolean registered = false;

        private UpdateConfigC2S(RegistryFriendlyByteBuf buf) {
            this(buf.readUtf());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(json);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }

        public static void register() {
            if (!registered) {
                PayloadTypeRegistry.playC2S().register(ID, CODEC);
                registered = true;
            }
        }
    }
}
*/
