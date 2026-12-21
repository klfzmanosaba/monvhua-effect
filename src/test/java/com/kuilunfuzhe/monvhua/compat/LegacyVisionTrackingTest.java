package com.kuilunfuzhe.monvhua.compat;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.commands.GiveCommand;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LegacyVisionTrackingTest {
    private static final String LEGACY = "minecraft:stone[vision_optimize:tracking_id=[I;1,2,3,4],minecraft:custom_model_data={floats:[2.0f]}]";
    private static final UUID ID = new UUID((1L << 32) | 2L, (3L << 32) | 4L);
    private static DataComponentType<UUID> tracking;
    private static CommandBuildContext context;
    private static boolean active;
    private static ClassLoader originalLoader;

    @AfterAll
    static void restoreLoader() {
        Thread.currentThread().setContextClassLoader(originalLoader);
    }

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void prepare() throws Exception {
        // GeckoLib uses ServiceLoader during container serialization. Load its SPI through Fabric too.
        originalLoader = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(LegacyVisionTrackingTest.class.getClassLoader());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var mod = FabricLoader.getInstance().getModContainer("monvhua").orElseThrow();
        var manifest = Files.readString(mod.findPath("fabric.mod.json").orElseThrow());
        var entries = JsonParser.parseString(manifest).getAsJsonObject().getAsJsonObject("entrypoints").getAsJsonArray("main");
        assertEquals(2, entries.size());
        active = entries.get(1).isJsonObject();
        if (active) {
            String name = entries.get(1).getAsJsonObject().get("value").getAsString();
            assertEquals("com.kuilunfuzhe.monvhua.magic.vision.VisionModule", name);
            var module = Class.forName(name);
            ((ModInitializer) module.getField("INSTANCE").get(null)).onInitialize();
        } else {
            assertEquals(LegacyVisionTracking.class.getName(), entries.get(1).getAsString());
            new LegacyVisionTracking().onInitialize();
        }
        tracking = (DataComponentType<UUID>) BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(LegacyVisionTracking.ID);
        assertNotNull(tracking);
        context = CommandBuildContext.simple(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),
                FeatureFlags.DEFAULT_FLAGS);
    }

    @Test
    void loadsGiveFunctionAndPreservesUnrelatedComponents() throws Exception {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        GiveCommand.register(dispatcher, context);
        var source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2, "test",
                Component.literal("test"), null, null);
        assertNotNull(CommandFunction.fromLines(ResourceLocation.parse("test:enter_game"), dispatcher, source,
                List.of("give @s " + LEGACY + " 2")));
        var stack = new ItemArgument(context).parse(new StringReader(LEGACY)).createItemStack(2, true);
        assertEquals(2, stack.getCount());
        assertEquals(List.of(2.0F), stack.get(DataComponents.CUSTOM_MODEL_DATA).floats());
        assertEquals(active ? ID : null, stack.get(tracking));
    }

    @Test
    void nestedStoredItemsRetainNamesAndCounts() {
        var original = new ItemStack(Items.STONE, 7);
        original.set(tracking, ID);
        original.set(DataComponents.CUSTOM_NAME, Component.literal("evidence"));
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(original)));
        var ops = context.createSerializationContext(NbtOps.INSTANCE);
        var encoded = ItemStack.CODEC.encodeStart(ops, box).getOrThrow();
        assertTrue(encoded.toString().contains("vision_optimize:tracking_id"));
        var decoded = ItemStack.CODEC.parse(ops, encoded).getOrThrow();
        var nested = decoded.get(DataComponents.CONTAINER).nonEmptyItems().iterator().next();
        assertEquals(active ? ID : null, nested.get(tracking));
        assertEquals(active, ItemStack.CODEC.encodeStart(ops, decoded).getOrThrow().toString().contains("vision_optimize:tracking_id"));
        assertEquals(7, nested.getCount());
        assertEquals("evidence", nested.getHoverName().getString());
        assertEquals(ID, original.get(tracking));
    }

    @Test
    void ignoresOnlyTheRetiredKeyAndDoesNotMutateSharedPatches() {
        var ordinary = DataComponentPatch.builder().set(DataComponents.REPAIR_COST, 2).build();
        assertSame(ordinary, LegacyVisionTracking.withoutRetiredId(ordinary));
        var patch = DataComponentPatch.builder().set(tracking, ID).set(DataComponents.REPAIR_COST, 4).build();
        var stack = new ItemStack(Items.STONE);
        stack.applyComponentsAndValidate(patch);
        assertEquals(active ? ID : null, stack.get(tracking));
        assertEquals(4, stack.get(DataComponents.REPAIR_COST));
        assertEquals(ID, patch.get(tracking).orElseThrow());
        var negative = DataComponentPatch.builder().remove(tracking).build();
        assertEquals(!active, LegacyVisionTracking.withoutRetiredId(negative).isEmpty());
    }

    @Test
    void invalidUuidsAndOtherUnknownComponentsStillFail() {
        var argument = new ItemArgument(context);
        assertThrows(CommandSyntaxException.class, () -> argument.parse(new StringReader(
                "minecraft:stone[vision_optimize:tracking_id=[I;1]]")));
        assertThrows(CommandSyntaxException.class, () -> argument.parse(new StringReader(
                "minecraft:stone[vision_optimize:other=1]")));
    }
}
