/*
 * hiromagic - a Minecraft Fabric witch-magic mod.
 * Copyright (C) 2026 HanMoShuangSheng (寒墨霜笙)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

/*
 * hiromagic —— 本模组的创作者及拥有者仅属于：寒墨霜笙。
 * 保留所有权利（All Rights Reserved），未经许可不得分发、修改或商用。
 */
package cn.blockforge.generated.modc6a83298;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import cn.blockforge.generated.modc6a83298.entity.BlackHoleOrbEntity;
import cn.blockforge.generated.modc6a83298.entity.FlyingDoorEntity;
import cn.blockforge.generated.modc6a83298.entity.LiquidOrbEntity;
import cn.blockforge.generated.modc6a83298.entity.OverloadAfterimageEntity;
import cn.blockforge.generated.modc6a83298.entity.ThrownWeaponEntity;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class GeneratedMod implements ModInitializer {
    public static final String MOD_ID = "hiromagic";
    /**
     * "投掷蓄力中"标记组件：只在蓄力期间挂在主手物品上，随装备包同步到所有客户端，
     * ItemStackThrowChargeMixin 据此把手持物品渲染成三叉戟蓄力外观（原版拉弓/拉矛姿态）。
     */
    public static final DataComponentType<Boolean> THROW_CHARGE = Registry.register(
        BuiltInRegistries.DATA_COMPONENT_TYPE,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "throw_charge"),
        // 1.21.8 起所有带编解码器的组件都会随背包同步包发给客户端（没有单独的 networkRequired）。
        // 同时保留持久化编解码器：断线重连后若客户端还残留标记，登录清理逻辑会统一抹掉。
        DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL).build()
    );
    public static final ResourceKey<Item> HEALING_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "healing_magic"));
    public static final Item HEALING_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        HEALING_ITEM_KEY,
        new HealingItem(new Item.Properties().stacksTo(1).setId(HEALING_ITEM_KEY))
    );
    /** "怪力"魔法物品：Power 标签 + 手持时启用整套怪力能力。 */
    public static final ResourceKey<Item> POWER_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "power_magic"));
    public static final Item POWER_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        POWER_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(POWER_ITEM_KEY))
    );
    /**
     * "灭世魔女"魔法物品：GrandWitch 标签 + 手持时启用能力一"魔女因子"、能力二"魔女杀手"（功能设计中）。
     * 血色天已迁往"管理员魔法二"。被动"创造飞行"：同时持有 GrandWitch + MonvhuaFull 即生效
     * （不用拿书，掉标签/沉默/旁观当场收回，见 ApocalypseSystem）。
     */
    public static final ResourceKey<Item> APOCALYPSE_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "apocalypse_magic"));
    public static final Item APOCALYPSE_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        APOCALYPSE_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(APOCALYPSE_ITEM_KEY))
    );
    /** "过载"魔法物品：Overload 标签 + 手持时启用超加速。 */
    public static final ResourceKey<Item> OVERLOAD_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "overload_magic"));
    public static final Item OVERLOAD_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        OVERLOAD_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(OVERLOAD_ITEM_KEY))
    );
    /** "感知"魔法物品：Perception 标签 + 手持时启用模糊感知/魔女之息。 */
    public static final ResourceKey<Item> PERCEPTION_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "perception_magic"));
    public static final Item PERCEPTION_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        PERCEPTION_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(PERCEPTION_ITEM_KEY))
    );
    /**
     * "幻视"魔法物品：Vision 标签 + 手持时启用遗痕/寻迹。纯内存脚印追踪，不生成任何实体。
     */
    public static final ResourceKey<Item> VISION_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "vision_magic"));
    public static final Item VISION_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        VISION_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(VISION_ITEM_KEY))
    );
    /**
     * "看守"魔法物品：guard 标签 + 手持时启用残骸之力/追猎/极速追杀/监管（被动残骸之躯只看标签）。
     * 外观沿用原版附魔书；沉默只暂停被动生命恢复，四个主动技能照常用（详见 GuardSystem）。
     */
    public static final ResourceKey<Item> GUARD_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "guard_magic"));
    public static final Item GUARD_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        GUARD_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(GUARD_ITEM_KEY))
    );
    /**
     * "漂浮"魔法物品：Floating 标签 + 手持时启用漂浮（创造式飞行，能量条 1000）；
     * 能力四"寻空蜡翼"与五"回归大地"是需 MonvhuaFull 的升空/降场表演（见 FloatQuakeSystem）；
     * 被动缓降看标签、被沉默时失效（伤害侧闸门见 EntityFloatFallMixin，沉默摔伤封顶见
     * LivingEntityFloatFallCapMixin，数值侧见 FloatSystem）。
     */
    public static final ResourceKey<Item> FLOAT_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "float_magic"));
    public static final Item FLOAT_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        FLOAT_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(FLOAT_ITEM_KEY))
    );
    /**
     * "液体操控"魔法物品：LiquidControl 标签；储液（水/血双池充能）、浸染（水球/血球）、
     * 避水术、剥离、落笔成画五个能力，实现见 LiquidControlSystem。外观沿用原版附魔书。
     */
    public static final ResourceKey<Item> LIQUID_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "liquid_magic"));
    public static final Item LIQUID_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        LIQUID_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(LIQUID_ITEM_KEY))
    );
    /**
     * "管理员魔法一"魔法物品：蓝色系，能力一"茈"（原怪力能力五"兹"更名迁入）、能力二"物资透"（容器描边透视）。
     * 仅限管理员（OP ≥2，创造视为管理员）、不受 Silenced 沉默影响；外观沿用原版附魔书。
     */
    public static final ResourceKey<Item> ADMIN_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "admin_magic"));
    public static final Item ADMIN_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        ADMIN_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(ADMIN_ITEM_KEY))
    );
    /**
     * "管理员魔法二"魔法物品：能力一"血色天"（由灭世魔女迁入，天空表现完全不变）。
     * 与管理员魔法一同款规矩：仅限管理员（OP ≥2，创造视为管理员）、不吃沉默、旁观者无效；
     * 不再需要 GrandWitch / MonvhuaFull 标签。外观沿用原版附魔书。
     */
    public static final ResourceKey<Item> ADMIN2_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "admin2_magic"));
    public static final Item ADMIN2_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        ADMIN2_ITEM_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(ADMIN2_ITEM_KEY))
    );
    /** 浇灌后留下的空药瓶；先注册它，药水物品才能把它设为饮用余物。 */
    public static final ResourceKey<Item> EMPTY_CURSED_BOTTLE_KEY = ResourceKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "empty_cursed_bottle"));
    public static final Item EMPTY_CURSED_BOTTLE = Registry.register(
        BuiltInRegistries.ITEM,
        EMPTY_CURSED_BOTTLE_KEY,
        new Item(new Item.Properties().stacksTo(16).setId(EMPTY_CURSED_BOTTLE_KEY))
    );
    /** 贴着 13 标签的药水瓶：右键饮用获得特雷德基姆，副手持有时可浇灌主手物品。 */
    public static final ResourceKey<Item> LABEL13_POTION_KEY = ResourceKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "label13_potion"));
    public static final Item LABEL13_POTION = Registry.register(
        BuiltInRegistries.ITEM,
        LABEL13_POTION_KEY,
        new Label13PotionItem(new Item.Properties().stacksTo(1).setId(LABEL13_POTION_KEY)
            .usingConvertsTo(EMPTY_CURSED_BOTTLE)
            .component(DataComponents.CONSUMABLE, Consumables.defaultDrink().consumeSeconds(1.6F).build()))
    );
    /** 数据驱动附魔的注册键；附魔本体由 data/hiromagic/enchantment/witchs_demise.json 提供。 */
    public static final ResourceKey<Enchantment> WITCH_DEMISE_ID = ResourceKey.create(
        Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(MOD_ID, "witchs_demise"));
    /**
     * 仪式剑：攻击伤害 8、攻击速度 1.6，数值与原版下界合金剑完全一致。
     * sword() 的两个参数都是"差值"不是"结果值"：伤害 = 3.0 + 合金加成 4.0 + 玩家基础 1 = 8；
     * 攻速 = 玩家基础 4.0 + (-2.4) = 1.6（与原版合金剑传参完全相同，写成 1.6 会变成 5.6）。
     * 被 13 号药水浇灌附魔后，由 WitchBrewSystem 改名为「祭礼剑」并附上献词。
     */
    public static final ResourceKey<Item> RITUAL_SWORD_KEY = ResourceKey.create(
        Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "ritual_sword"));
    public static final Item RITUAL_SWORD = Registry.register(
        BuiltInRegistries.ITEM,
        RITUAL_SWORD_KEY,
        new Item(new Item.Properties().stacksTo(1).setId(RITUAL_SWORD_KEY)
            .sword(ToolMaterial.NETHERITE, 3.0F, -2.4F))
    );
    /** 特雷德基姆状态效果。 */
    public static final MobEffect TREDGIM_EFFECT = Registry.register(
        BuiltInRegistries.MOB_EFFECT,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "tredgim"),
        new TredgimStatusEffect()
    );
    public static final Holder<MobEffect> TREDGIM = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(TREDGIM_EFFECT);
    /**
     * "染血"（液体操控·血球命中）：减速 15%，目标同时带"潮湿"（paoku 联动）时减速不生效。
     * 图标是用户给的水滴图的血红版（textures/mob_effect/blood_stained.png）。
     */
    public static final MobEffect BLOOD_STAINED_EFFECT = Registry.register(
        BuiltInRegistries.MOB_EFFECT,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "blood_stained"),
        new BloodStainedStatusEffect()
    );
    public static final Holder<MobEffect> BLOOD_STAINED = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(BLOOD_STAINED_EFFECT);
    /** "剥离"的流失伤害类型：靠数据文件挂 bypasses_armor / bypasses_enchantments /
     *  bypasses_effects / bypasses_resistance / bypasses_cooldown / no_knockback 标签，
     *  做到"护甲吸收不了、抗性减免不了"的真实伤害。 */
    public static final ResourceKey<net.minecraft.world.damagesource.DamageType> LIQUID_DRAIN_KEY =
        ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "liquid_drain"));
    /**
     * "猩红凝视"方块（注册 ID 沿用 gaze，兼容旧存档）：一格最多叠 3 只眼球，无碰撞、
     * 只有手持对应物品才破坏得了（光源方块同款规则）；眼球放下时朝放置者方向偏一点
     * 随机角度**定死**，之后只有瞳孔在动——锁定 4 格内带 View/Execution 命令标签的
     * 单位时瞳孔指向其头部（Execution 优先，同级盯最先进入的），没目标时在眼眶里乱转。
     * 逻辑与"目光"完全一致，只是渲染成猩红色。
     */
    /**
     * “猩红凝视”方块：沿用旧 `gaze` 注册 ID，已有世界中的方块不会消失。
     * 眼球布局、堆叠、破坏与追踪逻辑同“目光”，唯一区别是世界渲染和物品图标偏猩红。
     */
    public static final ResourceKey<Block> GAZE_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "gaze"));
    public static final GazeBlock GAZE_BLOCK = Registry.register(
        BuiltInRegistries.BLOCK,
        GAZE_BLOCK_KEY,
        new GazeBlock(BlockBehaviour.Properties.of()
            .setId(GAZE_BLOCK_KEY)
            .mapColor(MapColor.NONE)
            .noCollission()
            .noOcclusion()
            .instabreak()
            .sound(SoundType.GLASS)
            .overrideLootTable(Optional.empty()), true));
    public static final ResourceKey<Item> GAZE_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "gaze"));
    public static final Item GAZE_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        GAZE_ITEM_KEY,
        new BlockItem(GAZE_BLOCK, new Item.Properties().setId(GAZE_ITEM_KEY))
    );
    /** “目光”方块：严格使用用户提供贴图的原色，其他逻辑与猩红凝视完全一致。 */
    public static final ResourceKey<Block> PLAIN_GAZE_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "plain_gaze"));
    public static final GazeBlock PLAIN_GAZE_BLOCK = Registry.register(
        BuiltInRegistries.BLOCK,
        PLAIN_GAZE_BLOCK_KEY,
        new GazeBlock(BlockBehaviour.Properties.of()
            .setId(PLAIN_GAZE_BLOCK_KEY)
            .mapColor(MapColor.NONE)
            .noCollission()
            .noOcclusion()
            .instabreak()
            .sound(SoundType.GLASS)
            .overrideLootTable(Optional.empty()), false));
    public static final ResourceKey<Item> PLAIN_GAZE_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "plain_gaze"));
    public static final Item PLAIN_GAZE_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        PLAIN_GAZE_ITEM_KEY,
        new BlockItem(PLAIN_GAZE_BLOCK, new Item.Properties().setId(PLAIN_GAZE_ITEM_KEY))
    );
    public static final BlockEntityType<GazeBlockEntity> GAZE_BLOCK_ENTITY = Registry.register(
        BuiltInRegistries.BLOCK_ENTITY_TYPE,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "gaze"),
        FabricBlockEntityTypeBuilder.create(GazeBlockEntity::new, GAZE_BLOCK, PLAIN_GAZE_BLOCK).build()
    );
    /**
     * "禁行方块"：落位后，自身一格 + 正上方 70 格 + 正下方直到世界底部构成禁区。带 "player" 命令标签的玩家
     * 进区自动挂 Silenced（按所有权回收，不会误删别人给的沉默）、改不动区内任何方块：
     * 破坏取消、放置在生效前被拒（不吞物品），活塞推入与落沙也被 Mixin 拦下。
     * 全部判定见 {@link NoEntrySystem}。硬度 8 / 抗爆 240：普通苦力怕和 TNT 都炸不开。
     */
    public static final ResourceKey<Block> NO_ENTRY_BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "no_entry"));
    public static final NoEntryBlock NO_ENTRY_BLOCK = Registry.register(
        BuiltInRegistries.BLOCK,
        NO_ENTRY_BLOCK_KEY,
        new NoEntryBlock(BlockBehaviour.Properties.of()
            .setId(NO_ENTRY_BLOCK_KEY)
            .mapColor(MapColor.METAL)
            .strength(8.0f, 240.0f)
            .sound(SoundType.METAL))
    );
    public static final ResourceKey<Item> NO_ENTRY_ITEM_KEY = ResourceKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MOD_ID, "no_entry"));
    public static final Item NO_ENTRY_ITEM = Registry.register(
        BuiltInRegistries.ITEM,
        NO_ENTRY_ITEM_KEY,
        new BlockItem(NO_ENTRY_BLOCK, new Item.Properties().setId(NO_ENTRY_ITEM_KEY))
    );
    /**
     * "既视感"状态效果：魔女之息（感知能力二）给被注视目标挂的标记。
     * 轮廓渲染由 MinecraftClientGlowMixin 按 Perception 标签把关，只有魔法持有者看得见。
     */
    public static final MobEffect DEJA_VU_EFFECT = Registry.register(
        BuiltInRegistries.MOB_EFFECT,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "deja_vu"),
        new DejaVuStatusEffect()
    );
    public static final Holder<MobEffect> DEJA_VU = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(DEJA_VU_EFFECT);
    /** 超加速的全身残影：服务端同步、客户端用玩家皮肤+单色混合渲染，纯特效实体。 */
    public static final ResourceKey<EntityType<?>> OVERLOAD_AFTERIMAGE_KEY =
        ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "overload_afterimage"));
    public static final EntityType<OverloadAfterimageEntity> OVERLOAD_AFTERIMAGE = Registry.register(
        BuiltInRegistries.ENTITY_TYPE,
        OVERLOAD_AFTERIMAGE_KEY,
        FabricEntityTypeBuilder.<OverloadAfterimageEntity>create(MobCategory.MISC, OverloadAfterimageEntity::new)
            .dimensions(EntityDimensions.fixed(0.6f, 1.8f))
            .trackRangeBlocks(32)
            .build(OVERLOAD_AFTERIMAGE_KEY)
    );
    /** 能力二打飞的门/活板门：判定箱按携带方块细分，默认按整扇门的两格高外观初始化。 */
    public static final ResourceKey<EntityType<?>> FLYING_DOOR_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "flying_door"));
    public static final EntityType<FlyingDoorEntity> FLYING_DOOR = Registry.register(
        BuiltInRegistries.ENTITY_TYPE,
        FLYING_DOOR_KEY,
        FabricEntityTypeBuilder.<FlyingDoorEntity>create(MobCategory.MISC, FlyingDoorEntity::new)
            .dimensions(EntityDimensions.fixed(0.95f, 1.9f))
            .trackRangeBlocks(32)
            .build(FLYING_DOOR_KEY)
    );
    /** 能力三丢出去的物品：注册默认用最大门型判定箱，实际按物品缩到对应尺寸，避免运行中扩张导致原版位移修正。 */
    public static final ResourceKey<EntityType<?>> THROWN_WEAPON_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "thrown_weapon"));
    public static final EntityType<ThrownWeaponEntity> THROWN_WEAPON = Registry.register(
        BuiltInRegistries.ENTITY_TYPE,
        THROWN_WEAPON_KEY,
        FabricEntityTypeBuilder.<ThrownWeaponEntity>create(MobCategory.MISC, ThrownWeaponEntity::new)
            .dimensions(EntityDimensions.fixed(0.95f, 1.9f))
            .trackRangeBlocks(32)
            .build(THROWN_WEAPON_KEY)
    );
    /** 茈（原"兹"）：黑洞球实体（蓄力预览与飞行共用，客户端渲染球体+吸积盘）。 */
    public static final ResourceKey<EntityType<?>> ORB_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "black_hole_orb"));
    public static final EntityType<BlackHoleOrbEntity> ORB = Registry.register(
        BuiltInRegistries.ENTITY_TYPE,
        ORB_KEY,
        FabricEntityTypeBuilder.<BlackHoleOrbEntity>create(MobCategory.MISC, BlackHoleOrbEntity::new)
            .dimensions(EntityDimensions.fixed(0.9f, 0.9f))
            .trackRangeBlocks(40)
            .build(ORB_KEY)
    );
    /** 液体操控·浸染的水球/血球（KIND 数据流区分两种液体，客户端按 KIND 换贴图）。 */
    public static final ResourceKey<EntityType<?>> LIQUID_ORB_KEY = ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "liquid_orb"));
    public static final EntityType<LiquidOrbEntity> LIQUID_ORB = Registry.register(
        BuiltInRegistries.ENTITY_TYPE,
        LIQUID_ORB_KEY,
        FabricEntityTypeBuilder.<LiquidOrbEntity>create(MobCategory.MISC, LiquidOrbEntity::new)
            .dimensions(EntityDimensions.fixed(0.25f, 0.25f))
            .trackRangeBlocks(32)
            .build(LIQUID_ORB_KEY)
    );
    public static final CreativeModeTab HIROMAGIC_GROUP = Registry.register(
        BuiltInRegistries.CREATIVE_MODE_TAB,
        ResourceLocation.fromNamespaceAndPath(MOD_ID, "main"),
        FabricItemGroup.builder()
            .icon(() -> new ItemStack(Items.ENCHANTED_BOOK))
            .title(Component.translatable("itemGroup.hiromagic"))
            .displayItems((context, entries) -> {
                entries.accept(HEALING_ITEM);
                entries.accept(POWER_ITEM);
                entries.accept(APOCALYPSE_ITEM);
                entries.accept(OVERLOAD_ITEM);
                entries.accept(PERCEPTION_ITEM);
                entries.accept(VISION_ITEM);
                entries.accept(GUARD_ITEM);
                entries.accept(FLOAT_ITEM);
                entries.accept(LIQUID_ITEM);
                entries.accept(ADMIN_ITEM);
                entries.accept(ADMIN2_ITEM);
                entries.accept(LABEL13_POTION);
                entries.accept(EMPTY_CURSED_BOTTLE);
                entries.accept(RITUAL_SWORD);
                entries.accept(GAZE_ITEM);
                entries.accept(PLAIN_GAZE_ITEM);
                entries.accept(NO_ENTRY_ITEM);
            })
            .build()
    );

    public static final String ACTIVE_ABILITY = MOD_ID + ".active_ability";
    public static final String SELECTED_ABILITY = MOD_ID + ".selected_ability";
    /** 统一的沉默标签：存在时，治愈、怪力与漂浮的主动/被动能力都必须停用（漂浮的摔伤另有 4 颗心封顶）。 */
    public static final String SILENCED_TAG = "Silenced";
    /** 记分板目标名：用来记住玩家当前选中的技能。命令标签会在点其他物品栏时被清掉，所以不能用来存这个。 */
    public static final String SELECTED_OBJECTIVE = "hiromagic_sel";
    private static final ResourceLocation HEALTH_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "healing_health_boost");
    private static final Map<UUID, Integer> SOUL_HEAL_TICKS = new HashMap<>();
    private static final Map<UUID, LivingEntity> SOUL_HEAL_TARGETS = new HashMap<>();
    private static final Map<UUID, Integer> ACTION_COOLDOWNS = new HashMap<>();
    /** 直接回血兜底的冷却：不依赖原版再生效果的倒计时，避免出现“有粒子但不回血”。 */
    private static final Map<UUID, Integer> HEAL_PULSE_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Boolean> USE_PRESSED = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED_STATE = new HashMap<>();
    /** 当前会话内记住每个玩家选中的技能，作为记分板/命令标签之外的兜底 */
    private static final Map<UUID, Integer> SELECTED_MEMORY = new HashMap<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(HealPayload.ID, HealPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ToggleAbilityPayload.ID, ToggleAbilityPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UseStatePayload.ID, UseStatePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(Button5Payload.ID, Button5Payload.CODEC);
        PayloadTypeRegistry.playC2S().register(KickDoorPayload.ID, KickDoorPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(QuickMinePayload.ID, QuickMinePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BlacklistEditPayload.ID, BlacklistEditPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SummonEditPayload.ID, SummonEditPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(PotionPourPayload.ID, PotionPourPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SummonPoolPayload.ID, SummonPoolPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(HealStatePayload.ID, HealStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PowerStatePayload.ID, PowerStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ThrowPosePayload.ID, ThrowPosePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BlacklistListPayload.ID, BlacklistListPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BlacklistResultPayload.ID, BlacklistResultPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ApocalypseStatePayload.ID, ApocalypseStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BloodSkyPayload.ID, BloodSkyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OverloadStatePayload.ID, OverloadStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PerceptionStatePayload.ID, PerceptionStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PerceptionTargetsPayload.ID, PerceptionTargetsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(VisionStatePayload.ID, VisionStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(VisionFootprintsPayload.ID, VisionFootprintsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(VisionGhostPayload.ID, VisionGhostPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(GuardStatePayload.ID, GuardStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(GuardTargetsPayload.ID, GuardTargetsPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FloatStatePayload.ID, FloatStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FloatQuakePayload.ID, FloatQuakePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FloatQuakeForcePayload.ID, FloatQuakeForcePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AdminStatePayload.ID, AdminStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(Admin2StatePayload.ID, Admin2StatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ContainerEspPayload.ID, ContainerEspPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PotionPourStatePayload.ID, PotionPourStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(LiquidStatePayload.ID, LiquidStatePayload.CODEC);
        // 选择与开关由"手持的是哪本魔法书"路由：治愈归治愈，怪力归怪力，灭世魔女归灭世魔女，
        // 过载归过载，感知归感知。拿着别的模组的物品时这些包根本不会被发出来（见客户端按键轮询）。
        ServerPlayNetworking.registerGlobalReceiver(HealPayload.ID, (payload, context) ->
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                // 旁观者中央闸（本 bug 修复）：轮盘"选技能"也是魔法操作的一环，幽灵态一律拒收——
                // 各系统 select 内部查得不全，这里一道闸统一管住十本魔法书。
                if (spectatorBlocked(player)) return;
                if (player.getMainHandItem().is(ADMIN_ITEM)) {
                    AdminMagicSystem.select(player, payload.ability());
                } else if (player.getMainHandItem().is(ADMIN2_ITEM)) {
                    // 管理员魔法二（血色天）：与魔法一同款——不是管理员的判定交给服务端
                    AdminMagicSystem.leaveContext(player);
                    Admin2MagicSystem.select(player, payload.ability());
                } else {
                    // 非管理员魔法的任何轮盘选择都把释放魔法键上下文让回默认（怪力）
                    AdminMagicSystem.leaveContext(player);
                    if (player.getMainHandItem().is(POWER_ITEM)) PowerSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(APOCALYPSE_ITEM)) ApocalypseSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(OVERLOAD_ITEM)) OverloadSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(PERCEPTION_ITEM)) PerceptionSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(VISION_ITEM)) VisionSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(GUARD_ITEM)) GuardSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(FLOAT_ITEM)) FloatSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(LIQUID_ITEM)) LiquidControlSystem.select(player, payload.ability());
                    else if (player.getMainHandItem().is(HEALING_ITEM)) selectAbility(player, payload.ability());
                }
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(ToggleAbilityPayload.ID, (payload, context) ->
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                // 旁观者中央闸：所有魔法的开关/施法入口（含管理员）统一拒收（本 bug 修复）
                if (spectatorBlocked(player)) return;
                if (player.getMainHandItem().is(ADMIN_ITEM)) {
                    AdminMagicSystem.toggle(player, payload.ability());
                } else if (player.getMainHandItem().is(ADMIN2_ITEM)) {
                    AdminMagicSystem.leaveContext(player);
                    Admin2MagicSystem.toggle(player, payload.ability());
                } else {
                    // 非管理员魔法的任何开关动作同样让出释放魔法键上下文
                    // （正在蓄力茈时松手，仍会被 AdminMagicSystem 接走并安全收尾，见 Button5 路由）
                    AdminMagicSystem.leaveContext(player);
                    if (player.getMainHandItem().is(POWER_ITEM)) PowerSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(APOCALYPSE_ITEM)) ApocalypseSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(OVERLOAD_ITEM)) OverloadSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(PERCEPTION_ITEM)) PerceptionSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(VISION_ITEM)) VisionSystem.cast(player, payload.ability());
                    else if (player.getMainHandItem().is(GUARD_ITEM)) GuardSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(FLOAT_ITEM)) FloatSystem.toggle(player, payload.ability());
                    else if (player.getMainHandItem().is(LIQUID_ITEM)) LiquidControlSystem.toggle(player, payload.ability());
                    else toggleSelectedAbility(player, payload.ability());
                }
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(UseStatePayload.ID, (payload, context) ->
            context.server().execute(() -> {
                // KEY_CAST：释放魔法键的"按住施法"通道（治愈侧）。投掷/破门走 Button5Payload 通道。
                if (payload.key() == UseStatePayload.KEY_CAST) {
                    ServerPlayer player = context.player();
                    onCastPressed(player, payload.pressed());
                    if (payload.pressed() && !canUse(player)) {
                        USE_PRESSED.put(player.getUUID(), false);
                    } else {
                        USE_PRESSED.put(player.getUUID(), payload.pressed());
                    }
                }
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(Button5Payload.ID, (payload, context) ->
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                // 旁观者中央闸（本 bug 修复）：这条通道管着怪力投掷/丟人（抱起）、
                // 管理员茈蓄力、液体落笔成画——之前只靠各分支自查，观感上"旁观还能抱人"。
                // 在途蓄力不靠松手沿收尾：各系统 tick 的旁观清扫会在 1 tick 内自行掐掉。
                if (spectatorBlocked(player)) return;
                // 已经在蓄力：松手沿必须交还管理员魔法（哪怕中途换了手持物品）；
                // 否则按上下文分流：管理员上下文且"空手/持管理员书"→茈，其余→怪力。
                // 液体操控插在怪力之前：持液体书（或正在蓄力落笔成画）时，这条通道
                // 专供能力五"按住 1 秒蓄力"，不会被怪力的投掷/丟人抢走。
                if (AdminMagicSystem.isCharging(player)
                    || (AdminMagicSystem.isCurrentMagic(player)
                        && (player.getMainHandItem().isEmpty() || player.getMainHandItem().is(ADMIN_ITEM)))) {
                    AdminMagicSystem.onButton5(player, payload.pressed());
                } else if (LiquidControlSystem.isPaintCharging(player)
                    || player.getMainHandItem().is(LIQUID_ITEM)) {
                    LiquidControlSystem.onPaintCharge(player, payload.pressed());
                } else {
                    PowerSystem.onButton5(player, payload.pressed());
                }
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(KickDoorPayload.ID, (payload, context) ->
            context.server().execute(() -> {
                // 旁观者中央闸（本 bug 修复）：踹门走独立包，幽灵态一律拒收
                if (spectatorBlocked(context.player())) return;
                PowerSystem.kickDoor(context.player(), payload.pos());
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(QuickMinePayload.ID, (payload, context) ->
            context.server().execute(() -> {
                // 旁观者中央闸（本 bug 修复）：这条包按住期间会连续发，静默拦、不刷屏；
                // 服务端 quickMineTarget 里的 canUse 会顺手把这格的计时清掉。
                if (context.player().isSpectator()) {
                    PowerSystem.quickMineTarget(context.player(), false, payload.pos());
                    return;
                }
                PowerSystem.quickMineTarget(context.player(), payload.active(), payload.pos());
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(PotionPourPayload.ID, (payload, context) ->
            context.server().execute(() -> {
                // 旁观者中央闸：浇灌会改物品，幽灵态一样拒收（本 bug 修复）
                if (spectatorBlocked(context.player())) return;
                WitchBrewSystem.requestPour(context.player());
            })
        );
        ServerPlayNetworking.registerGlobalReceiver(BlacklistEditPayload.ID, (payload, context) ->
            context.server().execute(() -> PowerSystem.handleBlacklistEdit(context.server(), context.player(), payload))
        );
        // 可召唤生物配置面板：请求/保存召唤池（服务端校验实体存在性与权重区间）
        ServerPlayNetworking.registerGlobalReceiver(SummonEditPayload.ID, (payload, context) ->
            context.server().execute(() -> LiquidControlSystem.handleSummonEdit(context.player(), payload))
        );
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer joined = handler.player;
            SELECTED_MEMORY.put(joined.getUUID(), selectedAbility(joined));
            USE_PRESSED.put(joined.getUUID(), false);
            syncState(joined);
            PowerSystem.onJoin(joined);
            ApocalypseSystem.onJoin(joined);
            OverloadSystem.onJoin(joined);
            PerceptionSystem.onJoin(joined);
            VisionSystem.onJoin(joined);
            GuardSystem.onJoin(joined);
            FloatSystem.onJoin(joined);
            FloatQuakeSystem.onJoin(joined);
            AdminMagicSystem.onJoin(joined);
            Admin2MagicSystem.onJoin(joined);
            LiquidControlSystem.onJoin(joined);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SELECTED_MEMORY.remove(handler.player.getUUID());
            USE_PRESSED.remove(handler.player.getUUID());
            LAST_SYNCED_STATE.remove(handler.player.getUUID());
            HEALTH_BOOST_APPLIED.remove(handler.player.getUUID());
            HEAL_PULSE_COOLDOWNS.remove(handler.player.getUUID());
            LAST_HEAL_TARGET.remove(handler.player.getUUID());
            HEAL_HINT_AT.remove(handler.player.getUUID());
            // 灵魂疗愈的 48 分钟计时只存在内存里：目标在计时期间下线时若把 Healed
            // 一并存进玩家数据，内存表已无法跨重启/重登追回它，标签会永久残留。
            // 下线前主动回收，用户重新登录后不会带一个永远摘不掉的 Healed 标签。
            if (SOUL_HEAL_TICKS.remove(handler.player.getUUID()) != null) {
                SOUL_HEAL_TARGETS.remove(handler.player.getUUID());
                handler.player.removeTag("Healed");
            }
            PowerSystem.onDisconnect(handler.player);
            ApocalypseSystem.onDisconnect(handler.player);
            OverloadSystem.onDisconnect(handler.player);
            PerceptionSystem.onDisconnect(handler.player);
            VisionSystem.onDisconnect(handler.player);
            GuardSystem.onDisconnect(handler.player);
            FloatSystem.onDisconnect(handler.player);
            FloatQuakeSystem.onDisconnect(handler.player);
            AdminMagicSystem.onDisconnect(handler.player);
            Admin2MagicSystem.onDisconnect(handler.player);
            LiquidControlSystem.onDisconnect(handler.player);
            PowerSystem.onTargetDisconnect(handler.player);
            NoEntrySystem.cleanupPlayer(handler.player);
        });
        // 被动·快速破拆（黑名单制）：黑名单【之外】的方块都交给 PowerSystem 的按住左键计时器
        // （0.25 秒内必碎：方块本体不掉落，容器内容物照常掉落）。黑名单内的方块、以及
        // 原版本就拆不动的方块（基岩/屏障/命令方块等硬度为负）不进计时器，完全按原版挖掘规则走。
        // 原版普通挖掘只在"计时器正接管这一格"时屏蔽；计时器没跑起来就退回原版速度——
        // 接管只加速、不会让谁拆不动。创造模式不屏蔽（本来就没掉落）。
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            // 快速破拆系统在真正落手前主动派发同一事件；这次是我们自己的合成调用，
            // 不能让它被本监听器里的"计时器接管时屏蔽原版挖掘"规则拦下来。
            if (PowerSystem.isSyntheticQuickMineBreak()) return true;
            if (!PowerSystem.canUse(player)) return true;
            if (player.getAbilities().instabuild) return true;
            if (BlockBlacklistStore.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString())
                || state.getDestroySpeed(world, pos) < 0) return true;
            return !(player instanceof ServerPlayer sp) || !PowerSystem.hasActiveQuickMine(sp, pos);
        });
        // "猩红凝视"/"目光"：只有双手任一持有该颜色对应的物品才允许破坏（光源方块同理，创造也不例外）。
        // 客户端不拿着时轮廓隐藏、准星根本瞄不上，这里是服务端兜底，
        // 与上面的快速破拆黑名单是两套独立机制（黑名单只管"暴力破拆拆不动"这件事）。
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!(state.getBlock() instanceof GazeBlock gaze)) return true;
            Item required = gaze.getGazeItem();
            return player.getMainHandItem().is(required) || player.getOffhandItem().is(required);
        });
        // 禁行方块：带 "player" 标签的玩家破坏禁区内（含禁行方块本身）的任何方块 → 事件直接取消，
        // 方块不碎、不出掉落物。放在最后注册：前面快速破拆/凝视的规则互不干扰。
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
            NoEntrySystem.allowBreak(world, player, pos));
        // 禁行方块·桶（打水/倒液体）不走 BlockItem，只能在 UseBlockCallback 拦：
        // 目标格或侧面相邻格落在禁区内 → FAIL，液体一滴都进不去、原有的水也舀不走。
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
            (NoEntrySystem.denyBucketUse(player, world, hand, hitResult)
                || NoEntrySystem.denyZoneToolUse(player, world, hand, hitResult))
                ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        // 幻视能力三"过往之影"的高光动作采样：打实体 / 砍方块那一刻强行补记一帧。
        // 事件在客户端与服务端两侧都会触发，只认服务端那一路；返回 PASS 不干预原版判定。
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register(
            (player, world, hand, target, hitResult) -> {
                if (!world.isClientSide && player instanceof ServerPlayer sp) VisionSystem.onHighlight(sp);
                return net.minecraft.world.InteractionResult.PASS;
            });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register(
            (player, world, hand, pos, direction) -> {
                if (!world.isClientSide && player instanceof ServerPlayer sp) VisionSystem.onHighlight(sp);
                return net.minecraft.world.InteractionResult.PASS;
            });
        ServerLivingEntityEvents.AFTER_DAMAGE.register(WitchBrewSystem::onDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register(LiquidControlSystem::onDamage);
        // 落笔成画的画灵绝不攻击召唤者（本 bug 修复）：伤害兜底闸（目标锁定在 mixin 里拦）
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(LiquidControlSystem::allowDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register(LiquidControlSystem::onDeath);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (LivingEntity target : SOUL_HEAL_TARGETS.values()) {
                if (target != null) target.removeTag("Healed");
            }
            SOUL_HEAL_TICKS.clear();
            SOUL_HEAL_TARGETS.clear();
            PowerSystem.onServerStopping(server);
            WitchBrewSystem.resetTransient();
            PowerSystem.resetTransient();
            ApocalypseSystem.resetTransient();
            OverloadSystem.resetTransient();
            PerceptionSystem.resetTransient();
            VisionSystem.resetTransient();
            GuardSystem.resetTransient();
            FloatSystem.resetTransient();
            FloatQuakeSystem.resetTransient();
            AdminMagicSystem.resetTransient();
            Admin2MagicSystem.resetTransient();
            LiquidControlSystem.resetTransient();
            HEAL_PULSE_COOLDOWNS.clear();
            LAST_HEAL_TARGET.clear();
            NoEntrySystem.onServerStopping(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            NoEntrySystem.tick(server);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                clampHealedScore(player);
                tickPlayer(player);
                syncStateIfChanged(player);
            }
            SOUL_HEAL_TICKS.entrySet().removeIf(entry -> {
                LivingEntity target = SOUL_HEAL_TARGETS.get(entry.getKey());
                if (entry.getValue() <= 0 || target == null || target.isRemoved() || !target.isAlive()) {
                    if (target != null) target.removeTag("Healed");
                    SOUL_HEAL_TARGETS.remove(entry.getKey());
                    return true;
                }
                entry.setValue(entry.getValue() - 1);
                return false;
            });
            for (Map.Entry<UUID, LivingEntity> entry : SOUL_HEAL_TARGETS.entrySet()) {
                int remaining = SOUL_HEAL_TICKS.getOrDefault(entry.getKey(), 0);
                LivingEntity healed = entry.getValue();
                // 能力五只负责维持 Healed 标签，不产生任何治疗效果。
                // 计时仍然保留，用于在 48 分钟结束时自动移除标签。
            }
            ACTION_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
            HEAL_PULSE_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
            ACTION_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);
            HEAL_PULSE_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);
            PowerSystem.tick(server);
            ApocalypseSystem.tick(server);
            OverloadSystem.tick(server);
            PerceptionSystem.tick(server);
            VisionSystem.tick(server);
            GuardSystem.tick(server);
            FloatSystem.tick(server);
            FloatQuakeSystem.tick(server);
            AdminMagicSystem.tick(server);
            Admin2MagicSystem.tick(server);
            LiquidControlSystem.tick(server);
            WitchBrewSystem.tick(server);
        });
        long itemCount = BuiltInRegistries.ITEM.keySet().stream()
            .filter(id -> id.getNamespace().equals(MOD_ID)).count();
        long blockCount = BuiltInRegistries.BLOCK.keySet().stream()
            .filter(id -> id.getNamespace().equals(MOD_ID)).count();
        long effectCount = BuiltInRegistries.MOB_EFFECT.keySet().stream()
            .filter(id -> id.getNamespace().equals(MOD_ID)).count();
        org.slf4j.LoggerFactory.getLogger("hiromagic")
            .info("Hiromagic（希罗的魔法）已作为 monvhua 的一部分完成初始化：items={} blocks={} effects={}",
                itemCount, blockCount, effectCount);
    }

    /**
     * 开/关一个技能。触发源是客户端检测到"释放魔法键"（默认鼠标侧键5，控制界面可改）
     * 的按下沿后发来的 ToggleAbilityPayload：一次按下只发一个包，天然不会像原版 use
     * 那样每 4 tick 重复触发；旧版"右键轮询 + 锁存"的输入路径（会干扰吃东西等原版
     * 右键行为的那套）已整体删除。
     */
    public static void toggleSelectedAbility(ServerPlayer player, int requestedAbility) {
        if (!player.getMainHandItem().is(HEALING_ITEM)) return;
        if (requestedAbility < 1 || requestedAbility > 5) return;
        if (!player.getTags().contains("Heal")) {
            feedback(player, "治愈魔法需要 Heal 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            deactivateAll(player);
            feedback(player, "治愈魔法已被沉默", false);
            syncState(player);
            return;
        }
        if (!isUnlocked(player, requestedAbility)) {
            feedback(player, "这个技能尚未解锁", false);
            return;
        }
        setSelectedAbility(player, requestedAbility);
        // 能力二三五默认启用、无法关闭，走按住通道；一四是可脱手持续的开关。
        if (requestedAbility != 1 && requestedAbility != 4) {
            feedback(player, abilityName(requestedAbility) + "请长按释放魔法键使用", true);
            syncState(player);
            return;
        }
        String requested = ACTIVE_ABILITY + ":" + requestedAbility;
        boolean enabled = player.getTags().contains(requested);
        if (enabled) {
            player.removeTag(requested);
            if (requestedAbility == 4) releaseHealedTag(player);
            feedback(player, "已关闭：" + abilityName(requestedAbility), false);
        } else {
            player.addTag(requested);
            if (requestedAbility == 4) player.addTag("Healed");
            feedback(player, "已启用：" + abilityName(requestedAbility), true);
        }
        syncState(player);
    }

    /** 按住施法时由服务端给出准确原因；客户端不再靠旧同步状态吞掉按键。 */
    public static void onCastPressed(ServerPlayer player, boolean pressed) {
        if (!pressed) return;
        if (!player.getMainHandItem().is(HEALING_ITEM)) return;
        // 旁观者中央闸（本 bug 修复）：按住施法通道在幽灵态一律拒收
        if (spectatorBlocked(player)) return;
        if (!player.getTags().contains("Heal")) {
            feedback(player, "治愈魔法需要 Heal 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            deactivateAll(player);
            feedback(player, "治愈魔法已被沉默", false);
            syncState(player);
            return;
        }
    }

    /** 沉默/失去 Heal 标签时统一清掉所有持续技能，并把能力四带来的 Healed 标签一起收回。 */
    private static void deactivateAll(ServerPlayer player) {
        if (player.getTags().contains(ACTIVE_ABILITY + ":4")) releaseHealedTag(player);
        player.getTags().removeIf(tag -> tag.startsWith(ACTIVE_ABILITY + ":"));
        // 释放魔法键的"按住通道"必须当场归零：否则被沉默时正按着键，
        // 解除沉默的那一瞬间旧按键状态会被接着消费，看起来就像"沉默没生效"。
        USE_PRESSED.put(player.getUUID(), false);
        // 自愈铺下的再生只多活 3 秒也算"还在用魔法"：沉默/掉标签时立刻摘掉。
        // 只摘带魔法指纹的那份（ambient=true），玩家自己喝药水获得的再生不受影响。
        MobEffectInstance regen = player.getEffect(MobEffects.REGENERATION);
        // 时间也作为指纹：本模组每次只铺 3 秒（REGEN_DURATION），信标等来源的再生
        // 通常远长于 3 秒，不应在关闭自愈/被沉默时被一并摘掉。
        if (regen != null && regen.isAmbient() && regen.showIcon()
            && regen.getDuration() <= REGEN_DURATION) {
            player.removeEffect(MobEffects.REGENERATION);
        }
    }

    /**
     * 关闭不死魔女时收回 Healed 标签；
     * 但如果这份 Healed 是能力五（灵魂疗愈）的 48 分钟倒计时在持有，就留给倒计时收尾。
     */
    private static void releaseHealedTag(ServerPlayer player) {
        if (!SOUL_HEAL_TICKS.containsKey(player.getUUID())) player.removeTag("Healed");
    }

    private static void selectAbility(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(HEALING_ITEM)) return;
        if (!player.getTags().contains("Heal") || player.getTags().contains(SILENCED_TAG)) return;
        if (ability < 1 || ability > 5) return;
        if (!isUnlocked(player, ability)) {
            feedback(player, "这个技能尚未解锁", false);
            syncState(player);
            return;
        }
        setSelectedAbility(player, ability);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45f, 1.35f);
        syncState(player);
    }

    private static boolean canUse(Player player) {
        // 技能启用后可以脱手持续运行；只有 Heal/Silenced 标签决定魔法是否有效。
        // 旁观者模式一律不能用（与怪力同款 bug 修复；生命上限被动不在此列）。
        return player.getTags().contains("Heal") && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    /**
     * 旁观者中央闸：一切"主动施法"的 C2S 包入口统一拒收。
     * 各系统 canUse/isAdministrator 已同步封死旁观者，这道是兜底：
     * 覆盖"刚切模式、状态包还没回到客户端"的一两 tick 窗口，以及改包客户端。
     * 提示走 action bar（和沉默同款规格，不刷屏）；黑名单编辑这类纯管理配置不走这里。
     */
    static boolean spectatorBlocked(ServerPlayer player) {
        if (!player.isSpectator()) return false;
        feedback(player, "旁观者模式下无法使用魔法", false);
        return true;
    }

    private static boolean isUnlocked(Player player, int ability) {
        // 创造模式用于测试：直接解锁全部技能，不受 monvhua 分数和标签门槛影响。
        if (player.getAbilities().instabuild) return true;
        int score = score(player, "monvhua");
        return ability <= 2 || ability == 3 && score >= 45 || ability >= 4 && player.getTags().contains("MonvhuaFull");
    }

    private static int selectedAbility(Player player) {
        int stored = score(player, SELECTED_OBJECTIVE);
        if (stored >= 1 && stored <= 5) return stored;
        // 兼容旧档：记分板还没写过时回退读命令标签
        String selected = player.getTags().stream()
            .filter(tag -> tag.startsWith(SELECTED_ABILITY + ":"))
            .findFirst().orElse("");
        if (!selected.isEmpty()) {
            try {
                int parsed = Integer.parseInt(selected.substring((SELECTED_ABILITY + ":").length()));
                if (parsed >= 1 && parsed <= 5) {
                    if (player instanceof ServerPlayer serverPlayer) setSelectedAbility(serverPlayer, parsed);
                    return parsed;
                }
            } catch (NumberFormatException ignored) { }
        }
        // 最后兜底：本次会话记住的选择（命令标签可能被服务器上的数据包/插件清掉）
        if (player instanceof ServerPlayer serverPlayer) {
            return SELECTED_MEMORY.getOrDefault(serverPlayer.getUUID(), 1);
        }
        return 1;
    }

    private static void setSelectedAbility(ServerPlayer player, int ability) {
        setScore(player, SELECTED_OBJECTIVE, ability);
        SELECTED_MEMORY.put(player.getUUID(), ability);
        // 顺手把旧的命令标签清掉，避免以后再被读到
        player.getTags().removeIf(tag -> tag.startsWith(SELECTED_ABILITY + ":"));
    }

    private static boolean isPersistentActive(Player player, int ability) {
        return player.getTags().contains(ACTIVE_ABILITY + ":" + ability);
    }

    private static String abilityName(int ability) {
        return switch (ability) {
            case 1 -> "自愈";
            case 2 -> "治疗";
            case 3 -> "修复";
            case 4 -> "不死魔女";
            case 5 -> "灵魂疗愈";
            default -> "未知技能";
        };
    }

    static void feedback(ServerPlayer player, String message, boolean enabled) {
        player.displayClientMessage(Component.literal(message), true);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
            enabled ? 0.9f : 0.65f, enabled ? 1.15f : 0.75f);
    }

    static void feedback(Player player, String message, boolean enabled) {
        player.displayClientMessage(Component.literal(message), true);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
            enabled ? 0.9f : 0.65f, enabled ? 1.15f : 0.75f);
    }

    // ---------------------------------------------------------------- 私有音效通道

    /**
     * 魔法音效的唯一正规出口：**只有发动魔法的玩家本人听得见**。
     *
     * 背景（用户报的"启动幻视的叮其他玩家也能听见"根因）：1.21.8 里
     * {@code player.playSound(...)} 在服务端是"以玩家位置广播给周围所有人"，
     * {@code world.playSound(null, ...)} 更是全场广播——两种都不是"只给自己听"。
     * 真正只发给某一人的做法是服务端直接向这位玩家单独下发一条声音数据包：
     * 别的玩家客户端根本收不到这条包，自然什么都听不见。
     *
     * 坐标传施法者自己的位置或魔法效果所在位置都可以；音量/音调与原版一致。
     */
    public static void playPrivateSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound,
                                        SoundSource category, double x, double y, double z,
                                        float volume, float pitch) {
        if (player == null || sound == null) return;
        player.connection.send(new ClientboundSoundPacket(
            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), category, x, y, z, volume, pitch,
            player.getRandom().nextLong()));
    }

    /** 同上，但直接走玩家的"自身音道"（声音跟随头部、无方向感），适合"叮"这类界面反馈音。 */
    public static void playPrivateSound(ServerPlayer player, net.minecraft.sounds.SoundEvent sound,
                                        float volume, float pitch) {
        if (player == null || sound == null) return;
        player.playNotifySound(sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** 按 UUID 找到在线玩家后播放私有音效；人不在线就安静跳过（弹体音效常用）。 */
    public static void playPrivateSound(MinecraftServer server, UUID ownerUuid,
                                        net.minecraft.sounds.SoundEvent sound, SoundSource category,
                                        double x, double y, double z, float volume, float pitch) {
        if (server == null || ownerUuid == null || sound == null) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerUuid);
        if (owner != null) playPrivateSound(owner, sound, category, x, y, z, volume, pitch);
    }

    static int score(Player player, String objectiveName) {
        if (player.getServer() == null) return 0;
        Objective objective = player.getServer().getScoreboard().getObjective(objectiveName);
        if (objective == null) return 0;
        ReadOnlyScoreInfo score = player.getServer().getScoreboard()
            .getPlayerScoreInfo(ScoreHolder.forNameOnly(player.getName().getString()), objective);
        return score == null ? 0 : score.value();
    }

    static void setScore(ServerPlayer player, String objectiveName, int value) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(objectiveName);
        if (objective == null) {
            try {
                objective = scoreboard.addObjective(objectiveName, ObjectiveCriteria.DUMMY,
                    Component.literal("hiromagic"), ObjectiveCriteria.RenderType.INTEGER, false, null);
            } catch (RuntimeException ignored) {
                return;
            }
        }
        if (objective == null) return;
        try {
            scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(player.getName().getString()), objective).set(value);
        } catch (RuntimeException ignored) { }
    }

    /**
     * 1.21.8 之前这两个方法靠反射调旧签名硬抗；1.21.8 把 Scoreboard 接口改了
     * （getScore 不再返回 Optional、addObjective 换成 6 参数签名），反射全部静默失效。
     * 现在直接按本版本 API 读写。createObjective/dummyCriterion/scoreHolder 三段反射旧代码一并删除。
     */

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 Heal 标签；2 = 被沉默；3 = 旁观者（与客户端 GeneratedModClient.REASON_* 对应）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains("Heal")) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    private static int unlockedMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= 5; ability++) {
            if (isUnlocked(player, ability)) mask |= 1 << ability;
        }
        return mask;
    }

    private static void clampHealedScore(ServerPlayer player) {
        if (!player.getTags().contains("Healed") || player.getServer() == null) return;
        Scoreboard scoreboard = player.getServer().getScoreboard();
        Objective objective = scoreboard.getObjective("monvhua");
        if (objective == null) return;
        ScoreHolder holder = ScoreHolder.forNameOnly(player.getName().getString());
        ReadOnlyScoreInfo score = scoreboard.getPlayerScoreInfo(holder, objective);
        if (score != null && score.value() > 95) {
            scoreboard.getOrCreatePlayerScore(holder, objective).set(95);
        }
    }

    private static void tickPlayer(ServerPlayer player) {
        // 生命上限加成只跟"现在还拥不拥有治愈魔法"挂钩（Heal 标签；创造模式视为拥有，方便测试）：
        // 第一次拿到标签立刻 +2 颗心（4 点），此后按 monvhua 分数逐档变多；
        // 标签被移除或分数掉下阈值时，加成当场缩档/收回，血量跟着压回新上限，不再永久保留。
        // 注意：多出来的心是"拥有魔法"的被动，沉默（Silenced）不收回——沉默只封技能的施放。
        boolean hasHealingMagic = player.getTags().contains("Heal") || player.getAbilities().instabuild;
        int score = player.getAbilities().instabuild ? 70 : score(player, "monvhua");
        updateHealthBoost(player, hasHealingMagic ? (player.getAbilities().instabuild || player.getTags().contains("MonvhuaFull") ? 20 : score >= 45 ? 10 : score >= 25 ? 8 : score >= 10 ? 6 : 4) : 0);
        if (!canUse(player)) {
            deactivateAll(player);
            return;
        }
        if (isPersistentActive(player, 1)) {
            int amplifier = regenerationAmplifier(score);
            addRegeneration(player, amplifier);
            // 直接回血兜底：即使再生效果被其他模组覆盖/拒绝，自愈仍然会一口一口把血抬回来。
            applyDirectHeal(player, 1.0F + amplifier, true);
        }
        if (isPersistentActive(player, 4)) {
            // 真正按"开启与否"驱动，而不是只看解锁：
            // 创造模式开着切回生存、或分数掉下去解锁失效时，这里会把它关掉并收回 Healed。
            if (!isUnlocked(player, 4)) {
                player.removeTag(ACTIVE_ABILITY + ":4");
                releaseHealedTag(player);
                feedback(player, "权限不足，不死魔女已自动关闭", false);
            } else {
                if (!player.getTags().contains("Healed")) player.addTag("Healed");
                // "瞬间治疗 2"：每 tick 铺一层 1 tick 的瞬发治疗，脱手持续、不回血时零浪费
                player.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1, true, false, false));
            }
        }
        if (!Boolean.TRUE.equals(USE_PRESSED.get(player.getUUID()))) return;
        int selected = selectedAbility(player);
        if (!isUnlocked(player, selected)) return;
        switch (selected) {
            case 2 -> {
                // "空手或手持治愈魔法书"都算施法姿态：以前只认纯空手，可技能是在轮盘里选的，
                // 选完手里多半还捧着书——按住释放魔法键什么也不会发生，这就是"治疗不生效"的真相。
                if (healCastHandOk(player)) healTarget(player, regenerationAmplifier(score));
                else healCastHint(player, "治疗要空手或手持治愈魔法书施放：把" +
                    player.getMainHandItem().getHoverName().getString() + "收起来");
            }
            case 3 -> {
                if (!player.getMainHandItem().isEmpty() && !player.getMainHandItem().is(HEALING_ITEM)) {
                    repairHeldItem(player);
                }
            }
            case 5 -> {
                if (healCastHandOk(player)) soulHealTarget(player);
                else healCastHint(player, "灵魂疗愈要空手或手持治愈魔法书施放：把东西收起来");
            }
            default -> { }
        }
    }

    /** 治疗/灵魂疗愈的合法施法姿态：空手，或主手就是治愈魔法书本身。 */
    private static boolean healCastHandOk(ServerPlayer player) {
        ItemStack hand = player.getMainHandItem();
        return hand.isEmpty() || hand.is(HEALING_ITEM);
    }

    /** 按住施法但姿态不对/找不到目标时的动作栏提示：每人每 2 秒最多刷一条，不刷屏。 */
    private static final Map<UUID, Long> HEAL_HINT_AT = new HashMap<>();
    private static final long HEAL_HINT_INTERVAL_MS = 2000L;

    private static void healCastHint(ServerPlayer player, String message) {
        long now = System.currentTimeMillis();
        if (now - HEAL_HINT_AT.getOrDefault(player.getUUID(), 0L) < HEAL_HINT_INTERVAL_MS) return;
        HEAL_HINT_AT.put(player.getUUID(), now);
        player.displayClientMessage(Component.literal(message), true);
    }

    private static int regenerationAmplifier(int score) {
        return score >= 70 ? 2 : score >= 25 ? 1 : 0;
    }

    /** 一次铺多长的再生：3 秒，够把原版回血节点（每 50/25/12 tick 一次）完整倒数过去。 */
    private static final int REGEN_DURATION = 60;
    /** 剩余不足 0.5 秒才续接，避免把倒计时重置掉、导致永远踩不到回血节点。 */
    private static final int REGEN_REFRESH_AT = 10;

    private static void addRegeneration(LivingEntity entity, int amplifier) {
        // 原版再生只在"剩余时长 % 间隔 == 0"时回血（1 级每 50 tick、2 级 25、3 级 12）。
        // 以前每 tick 重铺 25 tick 的短效果，剩余时长总被重置，永远够不到节点，
        // 只有松开技能、效果倒数到 0 的那一瞬间才回一口血——这就是那个 bug 的根源。
        MobEffectInstance existing = entity.getEffect(MobEffects.REGENERATION);
        if (existing != null && existing.getAmplifier() == amplifier && existing.getDuration() > REGEN_REFRESH_AT) {
            return;
        }
        // 显示药水粒子与状态图标。亡灵按原版 ignores_poison_and_regen 免疫再生，
        // 这里不再用 mixin 强开；对亡灵/被拒绝的目标由 applyDirectHeal 的直接抬血兜底。
        entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REGEN_DURATION, amplifier, true, true, true));
    }

    /**
     * 治愈系索敌（治疗/灵魂疗愈共用）。
     * 旧版只认"5 格内最近的活物"：不分人兽、不分伤没伤——自己脚边黏着的宠物、
     * 队友（液体操控那位）牵着的画灵、路过的鸡和村民，永远比站在四五格外的
     * 受伤队友近，治疗一口全被它们吃掉；落在满血目标身上又毫无反应，
     * 看起来就像"技能索到自己、治不了别人"（画灵是从召唤池抽出的狼/兔等生物，
     * 并不是玩家分身；治疗的人也根本不用拥有液体操控，这是正常组队的实况）。
     * 现在改成三级优先：
     *   1. 准星瞄准谁就优先治疗谁（施法者本人的明确意愿，敌对生物也可救）；
     *   2. 没瞄准时，先挑残血的玩家，再挑残血的友方生物；
     *   3. 同组里谁近选谁（保留旧手感）。
     * requireWounded=true（治疗）时跳过满血目标；灵魂疗愈只挂标签，不要求残血。
     * 自动索敌跳过敌对怪物（免得给扑脸的僵尸喂血），画灵例外——那是友方召唤物。
     */
    private static LivingEntity target(Player player, boolean requireWounded) {
        LivingEntity aimed = aimedTarget(player);
        if (aimed != null && (!requireWounded || isHurt(aimed))) return aimed;
        AABB box = player.getBoundingBox().inflate(5.0);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, box,
            entity -> entity != player && entity.isAlive() && player.hasLineOfSight(entity)
                && (!requireWounded || isHurt(entity)) && autoHealable(entity));
        candidates.sort((a, b) -> {
            boolean aPlayer = a instanceof Player;
            boolean bPlayer = b instanceof Player;
            if (aPlayer != bPlayer) return aPlayer ? -1 : 1;
            return Double.compare(player.distanceToSqr(a), player.distanceToSqr(b));
        });
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    /**
     * 自动索敌（没瞄准）时的候选资格：敌对怪物（僵尸、骷髅这一类）不当治疗目标，
     * 免得混战里回头把扑脸的敌人奶满；但液体操控画出来的画灵例外——池子里
     * 配的可能就是敌对生物，那是队友花充能请来的友军，残血了理应当治。
     * 准星直接指着的目标不走这条规则：瞄谁治谁是施法者本人的选择。
     */
    private static boolean autoHealable(LivingEntity entity) {
        return !(entity instanceof Enemy) || entity.getTags().contains(LiquidControlSystem.PAINT_TAG);
    }

    /** 准星正指着的生物：6 格射线，且必须同时落在治疗范围盒内、看得见。 */
    private static LivingEntity aimedTarget(Player player) {
        if (!(player.pick(6.0, 0.0F, false) instanceof EntityHitResult hit)
            || !(hit.getEntity() instanceof LivingEntity living)
            || living == player || !living.isAlive()) return null;
        if (!player.getBoundingBox().inflate(5.0).intersects(living.getBoundingBox())) return null;
        return player.hasLineOfSight(living) ? living : null;
    }

    /** 血量不满即算"有伤"，是治疗系合法的候选目标。 */
    private static boolean isHurt(LivingEntity entity) {
        return entity.getHealth() < entity.getMaxHealth();
    }

    private static void healTarget(ServerPlayer player, int amplifier) {
        LivingEntity target = target(player, true);
        if (target != null) {
            announceHealTarget(player, target);
            addRegeneration(target, amplifier);
            applyDirectHeal(target, 1.0F + amplifier, true);
            spawnTargetParticles(target, ParticleTypes.HAPPY_VILLAGER);
            HEAL_HINT_AT.remove(player.getUUID()); // 找到目标：解除提示节流，下次卡住能立刻再提醒
        } else if (aimedTarget(player) != null) {
            // 瞄得挺准，只是对方满血：这不是"找不到目标"，得说清楚，免得误以为索敌坏了
            healCastHint(player, "瞄准的目标血量已满，不需要治疗");
        } else {
            healCastHint(player, "附近 5 格内没有受伤的施治目标（准星指向谁就优先治谁；对自己请用「自愈」）");
        }
    }

    /** 上一次"正在治疗：xxx"播报给谁：换目标才重播，按住施法期间不刷屏。 */
    private static final Map<UUID, UUID> LAST_HEAL_TARGET = new HashMap<>();

    /** 动作栏播报当前治疗目标，让"到底治了谁"一目了然。 */
    private static void announceHealTarget(ServerPlayer player, LivingEntity target) {
        UUID previous = LAST_HEAL_TARGET.put(player.getUUID(), target.getUUID());
        if (target.getUUID().equals(previous)) return;
        player.displayClientMessage(Component.literal("正在治疗：" + target.getName().getString()), true);
    }

    /**
     * 直接回血兜底：原版再生效果可能被别的效果覆盖，或被亡灵免疫规则拒绝，
     * 所以治愈魔法实际施法时还要直接抬一次生命值。冷却只用于“按住施法”路径，
     * 防止一个按键在同一 tick 重复回血；灵魂疗愈的定时脉冲由调用方控制。
     */
    private static void applyDirectHeal(LivingEntity entity, float amount, boolean usePulseCooldown) {
        if (!entity.isAlive() || entity.getHealth() <= 0.0F || entity.getHealth() >= entity.getMaxHealth()) return;
        UUID uuid = entity.getUUID();
        if (usePulseCooldown && HEAL_PULSE_COOLDOWNS.containsKey(uuid)) return;
        entity.heal(amount);
        if (usePulseCooldown) HEAL_PULSE_COOLDOWNS.put(uuid, 20);
    }

    private static void spawnTargetParticles(LivingEntity target, net.minecraft.core.particles.ParticleOptions particle) {
        if (!(target.level() instanceof ServerLevel world)) return;
        world.sendParticles(particle, target.getX(), target.getY(0.65), target.getZ(),
            8, 0.35, 0.45, 0.35, 0.02);
    }

    private static void repairHeldItem(ServerPlayer player) {
        if (ACTION_COOLDOWNS.containsKey(player.getUUID())) return;
        ItemStack stack = player.getMainHandItem();
        if (stack.is(HEALING_ITEM)) stack = player.getOffhandItem();
        if (stack.isDamageableItem() && stack.getDamageValue() > 0) {
            stack.setDamageValue(stack.getDamageValue() - 1);
            ACTION_COOLDOWNS.put(player.getUUID(), 20);
            feedback(player, "已修复 1 点耐久", true);
        }
    }

    private static void soulHealTarget(ServerPlayer player) {
        if (ACTION_COOLDOWNS.containsKey(player.getUUID())) return;
        // 灵魂疗愈只挂 Healed 标签，满血目标也算有效（保底 48 分钟被动），
        // 但同样吃"准星优先 + 玩家优先"，不再被身边的宠物/画灵截胡。
        LivingEntity target = target(player, false);
        if (target != null) {
            player.displayClientMessage(Component.literal("灵魂疗愈：" + target.getName().getString()), true);
            target.addTag("Healed");
            SOUL_HEAL_TARGETS.put(target.getUUID(), target);
            SOUL_HEAL_TICKS.put(target.getUUID(), 20 * 60 * 48);
            // 能力五只挂 Healed 标签，不直接回血，也不添加再生效果。
            spawnTargetParticles(target, ParticleTypes.SOUL);
            ACTION_COOLDOWNS.put(player.getUUID(), 20);
            HEAL_HINT_AT.remove(player.getUUID());
        } else {
            healCastHint(player, "附近 5 格内没有看得见的灵魂疗愈目标（准星指向谁就疗愈谁）");
        }
    }

    /** 每人当前已挂上的生命加成值；分数掉下阈值时要能"退下来"，见 updateHealthBoost。 */
    private static final Map<UUID, Integer> HEALTH_BOOST_APPLIED = new HashMap<>();

    /**
     * 把玩家生命上限调到"基础 + 额外"。extraHealth=0 时就是"收回"：摘掉加成，
     * 当前血量超过基础上限的部分当场压回去（失去 Heal 标签 / 分数掉档都走这里）。
     * 掉档换档（比如 10 → 8）：先摘旧加成 → 挂新加成 → 再把超过新上限的血量压回新上限，
     * 这样只会掉出档的那一小截，不会把整段加成对应的血量全扣掉。
     * 顺带兜底死亡重生/换维度后加成被原版清空的情况：发现标记不在了就重新挂。
     */
    private static void updateHealthBoost(ServerPlayer player, int extraHealth) {
        AttributeInstance attribute = player.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null) return;
        java.util.UUID uuid = player.getUUID();
        boolean present = attribute.getModifier(HEALTH_MODIFIER_ID) != null;
        int applied = HEALTH_BOOST_APPLIED.getOrDefault(uuid, 0);
        if (present && applied == extraHealth) return; // 数值没变且加成还在：什么都不做，避免每 tick 刷属性包
        if (present) attribute.removeModifier(HEALTH_MODIFIER_ID);
        if (extraHealth > 0) attribute.addTransientModifier(new AttributeModifier(HEALTH_MODIFIER_ID, extraHealth, AttributeModifier.Operation.ADD_VALUE));
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        HEALTH_BOOST_APPLIED.put(uuid, extraHealth);
    }

    /** 把黑名单整包发给某个玩家（登录时、打开界面时）。 */
    public static void sendBlacklistTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, new BlacklistListPayload(BlockBlacklistStore.ids()));
    }

    /** 黑名单变更后广播给所有在线玩家。 */
    public static void broadcastBlacklist(MinecraftServer server) {
        BlacklistListPayload payload = new BlacklistListPayload(BlockBlacklistStore.ids());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static void syncStateIfChanged(ServerPlayer player) {
        String state = stateKey(player);
        if (!state.equals(LAST_SYNCED_STATE.get(player.getUUID()))) syncState(player, state);
    }

    private static void syncState(ServerPlayer player) {
        syncState(player, stateKey(player));
    }

    private static void syncState(ServerPlayer player, String state) {
        LAST_SYNCED_STATE.put(player.getUUID(), state);
        ServerPlayNetworking.send(player,
            new HealStatePayload(selectedAbility(player), activeMask(player), canUse(player), blockReason(player), unlockedMask(player)));
    }

    private static String stateKey(ServerPlayer player) {
        return selectedAbility(player) + ":" + activeMask(player) + ":" + canUse(player) + ":" + blockReason(player) + ":" + unlockedMask(player);
    }

    /** 位掩码：bit N 为 1 表示能力 N 正在持续运行。能力一和能力四可能同时开启，单个数字装不下。 */
    private static int activeMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= 5; ability++) {
            if (isPersistentActive(player, ability)) mask |= 1 << ability;
        }
        return mask;
    }
}
