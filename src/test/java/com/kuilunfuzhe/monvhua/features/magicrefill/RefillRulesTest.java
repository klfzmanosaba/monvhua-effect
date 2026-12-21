package com.kuilunfuzhe.monvhua.features.magicrefill;

import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RefillRulesTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void missingFileDiffersFromSavedEmptyRules(@TempDir Path world) throws IOException {
        var path = world.resolve("data/monvhua_magic_refill.json");
        assertTrue(RefillStore.read(path).isEmpty());

        var rules = List.of(new RefillStore.Entry("First", "minecraft:book"),
                new RefillStore.Entry("Second", "some_missing_mod:item"));
        RefillStore.write(path, rules);
        assertEquals(rules, RefillStore.read(path).orElseThrow());

        RefillStore.write(path, List.of());
        assertEquals(List.of(), RefillStore.read(path).orElseThrow());
    }

    @Test
    void shipsExistingDefaultsInOrder() throws IOException {
        var stream = getClass().getResourceAsStream("/resourcepacks/magic-refill/data/monvhua/magic_replacements.json");
        assertNotNull(stream);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var rules = RefillStore.read(reader);
            assertEquals(20, rules.size());
            assertFalse(rules.stream().anyMatch(rule -> rule.tag().equals("Floating")));
            assertEquals("WitchSlayer", rules.getFirst().tag());
            assertEquals("henshin", rules.getLast().tag());
        }
    }

    @Test
    void invalidAndDuplicateRulesCannotLoad() {
        assertThrows(IOException.class, () -> RefillStore.read(new StringReader("{}")));
        assertThrows(IOException.class, () -> RefillStore.read(new StringReader("""
                [{"tag":"t","item":"minecraft:book"},{"tag":"t","item":"minecraft:stick"}]
                """)));
        assertFalse(RefillStore.validTag("two tags"));
        assertNull(RefillStore.parseItemId("minecraft:"));
        assertNull(RefillStore.parseItemId("minecraft:book[minecraft:custom_data={}]"));
    }

    @Test
    void tagChangesPreserveComponentsAndItemChangesUseNewDefaults() {
        String item = "minecraft:book[minecraft:custom_data={ability:1b,is_magic:1b}]";
        var rule = new RefillStore.Entry("OldTag", item);
        assertEquals(new RefillStore.Entry("NewTag", item), rule.edit("NewTag", RefillStore.parseItemId("book")));
        assertEquals(new RefillStore.Entry("NewTag", "minecraft:stick"),
                rule.edit("NewTag", RefillStore.parseItemId("minecraft:stick")));
    }

    @Test
    void validatesItemRegistryAndMergesMarkerIntoCustomData() {
        var parser = new ItemParser(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        assertTrue(RefillRules.template(parser, "minecraft:not_a_real_item").isEmpty());
        assertTrue(RefillRules.template(parser, "minecraft:air").isEmpty());
        assertTrue(RefillRules.template(parser, "minecraft:book trailing").isEmpty());

        var stack = RefillRules.template(parser, "minecraft:book[minecraft:custom_data={ability:1b}]");
        assertTrue(stack.is(Items.BOOK));
        assertTrue(RefillRules.isMagic(stack));
        assertTrue(stack.get(DataComponents.CUSTOM_DATA).copyTag().contains("ability"));
    }
}
