package com.kuilunfuzhe.monvhua.compat;

import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Read the retired component before datapack parsing. Never use it for live tracking. */
public final class LegacyVisionTracking {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("vision_optimize", "tracking_id");
    private static DataComponentType<UUID> retiredType;

    private LegacyVisionTracking() {}

    public static void register() {
        retiredType = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ID,
                DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).build());
    }

    public static DataComponentPatch withoutRetiredId(DataComponentPatch patch) {
        var type = retiredType;
        // A missing entry returns null. An explicit removal is also a reference to the retired ID.
        if (type == null || patch.isEmpty() || patch.get(type) == null) {
            return patch;
        }
        return patch.forget(component -> component == type);
    }
}
