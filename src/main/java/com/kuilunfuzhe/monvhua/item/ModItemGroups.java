package com.kuilunfuzhe.monvhua.item;

import com.kuilunfuzhe.monvhua.features.evil_eyes.Evil_Eyes;
import com.kuilunfuzhe.monvhua.features.forensics.cards.ClueCardItems;
import com.kuilunfuzhe.monvhua.features.forensics.physics.CorpseHistoryController;
import com.kuilunfuzhe.monvhua.item.area_tip.AreaTipItems;
import com.kuilunfuzhe.monvhua.item.commandpanel.CommandPanelItems;
import com.kuilunfuzhe.monvhua.item.gazeguidance.ModItems;
import com.kuilunfuzhe.monvhua.item.gravity.GravityItems;
import com.kuilunfuzhe.monvhua.item.imitate.ImitateItem;
import com.kuilunfuzhe.monvhua.item.mirror.mirror_of_then_and_now;
import com.kuilunfuzhe.monvhua.item.modblock.moditems.Assembly_ModItems;
import com.kuilunfuzhe.monvhua.item.paint.PaintItems;
import com.kuilunfuzhe.monvhua.item.plant.PlantMagicItems;
import com.kuilunfuzhe.monvhua.item.through.ThroughItem;
import com.kuilunfuzhe.monvhua.item.swing.SwingAssemblyItems;
import com.kuilunfuzhe.monvhua.features.portal.PortalItems;
import com.kuilunfuzhe.monvhua.features.possession.PossessionFeature;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public class ModItemGroups {
    public static final ResourceKey<CreativeModeTab> MAIN_GROUP_KEY = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath("monvhua", "main_group"));
    public static final String MAIN_GROUP_TITLE = "魔法少女的溃论覆辙◆魔法重构";

    public static CreativeModeTab MAIN_GROUP;

    public static void initialize() {
        MAIN_GROUP = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MAIN_GROUP_KEY,
                FabricItemGroup.builder()
                        .title(Component.literal(MAIN_GROUP_TITLE))
                        .icon(() -> new ItemStack(Evil_Eyes.CLAIRVOYANCE_ITEM))
                        .displayItems((displayContext, entries) -> {
                            entries.accept(Evil_Eyes.CLAIRVOYANCE_ITEM);
                            entries.accept(ModItems.MAGIC_STICK);
                            entries.accept(GravityItems.GRAVITY_WAND);
                            entries.accept(AreaTipItems.AREA_TIP_STICK);
                            entries.accept(PlantMagicItems.PLANT_WAND);
                            entries.accept(SwingAssemblyItems.ASSEMBLE_STICK);
                            entries.accept(ThroughItem.THROUGH_ITEM);
                            entries.accept(mirror_of_then_and_now.MIRROR_ITEM);
                            entries.accept(PossessionFeature.POSSESSION_ITEM);
                            entries.accept(CommandPanelItems.COMMAND_PANEL);
                            entries.accept(PortalItems.FRAME_ITEM);
                            entries.accept(ImitateItem.IMITATE_ITEM);
                            entries.accept(PaintItems.PAINT_BRUSH);
                            entries.accept(PaintItems.PAINT_SPRAY_CAN);
                            entries.accept(PaintItems.ERASER);
                            entries.accept(PaintItems.PAINT_PAPER);
                            entries.accept(PaintItems.PAINT_BUCKET);
                            entries.accept(com.kuilunfuzhe.monvhua.features.forensics.cards.ClueCardItems.BLANK);
                            entries.accept(com.kuilunfuzhe.monvhua.features.forensics.cards.ClueCardItems.CARD);
                            entries.accept(com.kuilunfuzhe.monvhua.features.forensics.cards.ClueCardItems.BAG);
                            entries.accept(Assembly_ModItems.DRAWING_BOARD_ITEM);
                            entries.accept(Assembly_ModItems.TORSO_ITEM);
                            entries.accept(Assembly_ModItems.LEFT_ARM_ITEM);
                            entries.accept(Assembly_ModItems.RIGHT_ARM_ITEM);
                            entries.accept(Assembly_ModItems.LEFT_LEG_ITEM);
                            entries.accept(Assembly_ModItems.RIGHT_LEG_ITEM);
                            entries.accept(Assembly_ModItems.HEAD_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_HEAD_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_TORSO_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_LEFT_ARM_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_RIGHT_ARM_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_LEFT_LEG_ITEM);
                            entries.accept(Assembly_ModItems.SKELETAL_RIGHT_LEG_ITEM);
                            entries.accept(CorpseHistoryController.History_Cortol_ITEM);
                            entries.accept(com.kuilunfuzhe.monvhua.features.forensics.physics.CorpseGrabController.ITEM);
                            entries.accept(ClueCardItems.MANAGER);
                        })
                        .build()
        );
    }
}
