package com.kuilunfuzhe.monvhua.features.vowfx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.kuilunfuzhe.monvhua.MonvhuaMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class VowFxClient {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("monvhua/vowfx.json");
    private static boolean enabled = true;

    private VowFxClient() {}

    public static void initialize() {
        load();
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.monvhua.vowfx",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "category.monvhua"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null) setEnabled(!enabled);
            }
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(literal("vowfx")
                        .executes(context -> setEnabled(!enabled))
                        .then(literal("on").executes(context -> setEnabled(true)))
                        .then(literal("off").executes(context -> setEnabled(false)))));
    }

    public static boolean isEnabled() {
        return enabled;
    }

    private static int setEnabled(boolean value) {
        enabled = value;
        boolean saved = save();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            var message = Component.translatable(enabled ? "message.monvhua.vowfx.on" : "message.monvhua.vowfx.off");
            if (!saved) message.append(Component.translatable("message.monvhua.vowfx.unsaved"));
            player.displayClientMessage(message, false);
        }
        return 1;
    }

    private static void load() {
        if (!Files.isRegularFile(CONFIG)) return;
        try (var reader = Files.newBufferedReader(CONFIG, StandardCharsets.UTF_8)) {
            Settings settings = GSON.fromJson(reader, Settings.class);
            if (settings != null && settings.enabled != null) enabled = settings.enabled;
        } catch (IOException | RuntimeException exception) {
            MonvhuaMod.LOGGER.warn("Could not read vow effect settings", exception);
        }
    }

    private static boolean save() {
        try {
            Files.createDirectories(CONFIG.getParent());
            try (var writer = Files.newBufferedWriter(CONFIG, StandardCharsets.UTF_8)) {
                GSON.toJson(new Settings(enabled), writer);
            }
            return true;
        } catch (IOException | com.google.gson.JsonIOException exception) {
            MonvhuaMod.LOGGER.warn("Could not save vow effect settings", exception);
            return false;
        }
    }

    private record Settings(Boolean enabled) {}
}
