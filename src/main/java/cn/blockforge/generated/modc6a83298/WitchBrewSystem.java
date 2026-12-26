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

package cn.blockforge.generated.modc6a83298;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.Vec3;

/** 特雷德基姆、浇灌动画和「魔女消亡之时」的服务端权威逻辑。 */
public final class WitchBrewSystem {
    public static final int POUR_TICKS = 25;
    private static final int CURSE_DURATION = 15 * 60 * 20;
    private static final double MAX_DEMISE_REDUCTION = 10.0D;
    private static final String SILENCE_OBJECTIVE = "hiromagic_tred_sil";
    private static final int SILENCE_NONE = 0;
    private static final int SILENCE_OWNER = 1;
    private static final int SILENCE_OBSERVER = 2;

    public static final ResourceLocation TREDGIM_HEALTH_MODIFIER = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "tredgim_health");
    public static final ResourceLocation DEMISE_HEALTH_MODIFIER = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "witch_demise_health");

    private static final Map<UUID, Integer> POURING = new HashMap<>();

    private WitchBrewSystem() {
    }

    public static void requestPour(ServerPlayer player) {
        if (POURING.containsKey(player.getUUID())) return;
        if (!player.getOffhandItem().is(GeneratedMod.LABEL13_POTION)) return;

        ItemStack main = player.getMainHandItem();
        if (main.isEmpty() || main.is(GeneratedMod.LABEL13_POTION)) {
            GeneratedMod.feedback(player, "浇灌需要副手拿药水、主手拿要浇灌的物品", false);
            return;
        }

        POURING.put(player.getUUID(), 0);
        broadcastPourState(player, true);
        player.playNotifySound(SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.75F, 1.15F);
    }

    /** 开始/结束信号广播给"看得见他"的玩家：自己第一人称、别人第三人称都走手臂动画。 */
    private static void broadcastPourState(ServerPlayer player, boolean start) {
        PotionPourStatePayload payload = new PotionPourStatePayload(player.getUUID(), start);
        ServerPlayNetworking.send(player, payload);
        for (ServerPlayer watcher : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(player)) {
            if (watcher != player) ServerPlayNetworking.send(watcher, payload);
        }
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Integer>> iterator = POURING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !player.isAlive()) {
                iterator.remove();
                if (player != null) broadcastPourState(player, false);
                continue;
            }

            int ticks = entry.getValue() + 1;
            if (ticks >= 9 && ticks <= 18) {
                Vec3 look = player.getViewVector(1.0F);
                double x = player.getX() + look.x * 0.55D;
                double y = player.getY() + 1.15D + look.y * 0.35D;
                double z = player.getZ() + look.z * 0.55D;
                player.level().sendParticles(ParticleTypes.EFFECT, x, y, z, 5,
                    0.10D, 0.16D, 0.10D, 0.02D);
            }

            if (ticks >= POUR_TICKS) {
                iterator.remove();
                finishPour(player);
            } else {
                entry.setValue(ticks);
            }
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            releaseSilenceIfEffectEnded(player);
        }
    }

    private static void finishPour(ServerPlayer player) {
        broadcastPourState(player, false);
        ItemStack offHand = player.getOffhandItem();
        ItemStack mainHand = player.getMainHandItem();
        if (!offHand.is(GeneratedMod.LABEL13_POTION)
            || mainHand.isEmpty() || mainHand.is(GeneratedMod.LABEL13_POTION)) {
            GeneratedMod.feedback(player, "浇灌被打断了", false);
            return;
        }

        Holder<Enchantment> enchantment = getDemiseEnchantment(player.getServer());
        if (enchantment == null) {
            GeneratedMod.feedback(player, "附魔注册数据还没有加载，浇灌未完成", false);
            return;
        }

        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(GeneratedMod.EMPTY_CURSED_BOTTLE));
        // 不能用 EnchantmentHelper.apply：物品原本没有附魔组件时它会静默跳过（直接返回，什么都不写），
        // 导致浇灌"成功"但武器上根本没挂附魔。这里显式基于当前附魔（没有则为空）重建组件再写回。
        ItemEnchantments.Mutable builder =
            new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(mainHand));
        builder.set(enchantment, 1);
        EnchantmentHelper.setEnchantments(mainHand, builder.toImmutable());
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.05F);

        // 仪式剑被浇灌后改名「祭礼剑」，并附上紫色斜体的五行献词（静默完成，不发消息）。
        if (mainHand.is(GeneratedMod.RITUAL_SWORD)) {
            mainHand.set(DataComponents.CUSTOM_NAME, purpleItalic("item.hiromagic.ritual_sword.poured"));
            mainHand.set(DataComponents.LORE, new ItemLore(java.util.List.of(
                purpleItalic("item.hiromagic.ritual_sword.lore.1"),
                purpleItalic("item.hiromagic.ritual_sword.lore.2"),
                purpleItalic("item.hiromagic.ritual_sword.lore.3"),
                purpleItalic("item.hiromagic.ritual_sword.lore.4"),
                purpleItalic("item.hiromagic.ritual_sword.lore.5"))));
        }
    }

    private static Component purpleItalic(String key) {
        return Component.translatable(key).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC);
    }

    /** 特雷德基姆每 1.25 秒触发一次：在原有削减的基础上再把生命上限压低半颗心（1 点），上不封顶、保底半颗心。 */
    public static void reduceTredgimHealth(LivingEntity entity) {
        reduceMaxHealth(entity, TREDGIM_HEALTH_MODIFIER, 1.0D);
    }

    /**
     * AFTER_DAMAGE 事件入口。
     * 注意：这个版本的 Fabric 把事件回调参数换了含义——第一个 float 是 damage() 内部的中间变量
     * （不再是"实际造成的伤害"），布尔值表示"这一下是否被盾牌挡过"，正常命中时恒为 false。
     * 旧代码按 {@code if (!entityWasDamaged) return;} 判断，导致每一次正常命中都被当成"没受伤"
     * 直接跳过，诅咒从不触发。这里改为只看第二个 float：方法结束时它等于扣掉格挡后的伤害，
     * 大于 0 说明这一下确实打在身上（完全被盾牌挡掉时为 0，不触发）。
     */
    public static void onDamage(LivingEntity target, DamageSource source, float unusedAmount, float damageAfterBlock,
                                boolean unusedBlocked) {
        if (damageAfterBlock <= 0.0F || Float.isNaN(damageAfterBlock)) return;
        Entity attacker = source.getEntity();
        // 旁观者中央闸（本 bug 修复）：幽灵态打出的伤害不挂消亡诅咒（本不该有这一下，兜底）
        if (!(attacker instanceof ServerPlayer) || attacker == target || attacker.isSpectator()) return;

        ItemStack weapon = source.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) return;
        Holder<Enchantment> enchantment = getDemiseEnchantment(((ServerPlayer) attacker).getServer());
        if (enchantment == null || EnchantmentHelper.getItemEnchantmentLevel(enchantment, weapon) <= 0) return;

        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CURSE_DURATION, 2, false, true, true));
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, CURSE_DURATION, 0, false, true, true));
        target.addEffect(new MobEffectInstance(GeneratedMod.TREDGIM, CURSE_DURATION, 0, false, true, true));
        removeBeneficialEffects(target);
        // 每一刀都要削减：削减量 = 这一下实际打出的伤害（单次至多 5 颗心 = 10 点），
        // 同一目标的削减量逐刀累计、没有总量封顶，只保留"至少剩半颗心"的保底。
        reduceMaxHealth(target, DEMISE_HEALTH_MODIFIER, Math.min(damageAfterBlock, MAX_DEMISE_REDUCTION));
    }

    private static void removeBeneficialEffects(LivingEntity target) {
        List<Holder<net.minecraft.world.effect.MobEffect>> remove = new ArrayList<>();
        for (MobEffectInstance instance : target.getActiveEffects()) {
            if (instance.getEffect().value().getCategory() == MobEffectCategory.BENEFICIAL) {
                remove.add(instance.getEffect());
            }
        }
        for (Holder<net.minecraft.world.effect.MobEffect> effect : remove) {
            target.removeEffect(effect);
        }
    }

    /**
     * 把生命上限再压低 amount 点（在该修饰符已累计的削减量上继续叠加）：
     * 修饰符按 id 各管各的账——特雷德基姆和「魔女消亡之时」互不干扰、可并行叠加。
     * 保底：这一个修饰符最多压到"离基础值还差 1 点（半颗心）"为止，防止上限直接归零。
     * 用 overwritePersistentModifier 替换旧值：既当场生效、又随实体存档
     * （addPersistentModifier 遇到同 id 会抛异常，updateModifier 又不写存档层，都不对）。
     */
    private static void reduceMaxHealth(LivingEntity entity, ResourceLocation modifierId, double amount) {
        AttributeInstance attribute = entity.getAttribute(Attributes.MAX_HEALTH);
        if (attribute == null || amount <= 0.0D) return;

        AttributeModifier old = attribute.getModifier(modifierId);
        double currentReduction = old == null ? 0.0D : Math.max(0.0D, -old.amount());
        double nextReduction = currentReduction + amount;
        nextReduction = Math.min(nextReduction, Math.max(0.0D, attribute.getBaseValue() - 1.0D));
        if (nextReduction <= currentReduction) return;

        attribute.addOrReplacePermanentModifier(new AttributeModifier(modifierId, -nextReduction,
            AttributeModifier.Operation.ADD_VALUE));
    }

    public static void claimSilence(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return;
        boolean tagged = player.getTags().contains(GeneratedMod.SILENCED_TAG);
        int record = GeneratedMod.score(player, SILENCE_OBJECTIVE);
        if (!tagged) {
            player.addTag(GeneratedMod.SILENCED_TAG);
            GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SILENCE_OWNER);
        } else if (record == SILENCE_NONE) {
            GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SILENCE_OBSERVER);
        }
    }

    /**
     * 由另一个沉默来源转交所有权时调用：特雷德基姆仍在生效、Silenced 标签还在，
     * 就把本系统的记录升级为"自己拥有"。之后效果结束时由本系统负责回收。
     */
    public static void claimSilenceOwnership(ServerPlayer player) {
        if (!player.hasEffect(GeneratedMod.TREDGIM)) return;
        if (!player.getTags().contains(GeneratedMod.SILENCED_TAG)) return;
        GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SILENCE_OWNER);
    }

    public static void releaseSilence(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return;
        int record = GeneratedMod.score(player, SILENCE_OBJECTIVE);
        if (record == SILENCE_OWNER) {
            if (!NoEntrySystem.inSilenceZone(player)) {
                player.removeTag(GeneratedMod.SILENCED_TAG);
            } else {
                // 仍在禁区内：标签不能删，把所有权转交给禁区系统，离开时由它回收
                NoEntrySystem.claimSilenceOwnership(player);
            }
        }
        if (record != SILENCE_NONE) GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SILENCE_NONE);
    }

    private static void releaseSilenceIfEffectEnded(ServerPlayer player) {
        int record = GeneratedMod.score(player, SILENCE_OBJECTIVE);
        if (record == SILENCE_NONE || player.hasEffect(GeneratedMod.TREDGIM)) return;
        if (record == SILENCE_OWNER) {
            if (!NoEntrySystem.inSilenceZone(player)) {
                player.removeTag(GeneratedMod.SILENCED_TAG);
            } else {
                NoEntrySystem.claimSilenceOwnership(player);
            }
        }
        GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SILENCE_NONE);
    }

    public static void resetTransient() {
        POURING.clear();
    }

    private static Holder<Enchantment> getDemiseEnchantment(MinecraftServer server) {
        if (server == null) return null;
        try {
            Registry<Enchantment> registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            return registry.get(GeneratedMod.WITCH_DEMISE_ID.location()).orElse(null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** 这件武器是否带「魔女消亡之时」附魔（液体操控·落笔成画的一击必杀判定复用）。 */
    public static boolean hasDemise(MinecraftServer server, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Holder<Enchantment> enchantment = getDemiseEnchantment(server);
        return enchantment != null && EnchantmentHelper.getItemEnchantmentLevel(enchantment, stack) > 0;
    }
}
