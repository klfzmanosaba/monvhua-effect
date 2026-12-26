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

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** 贴着 13 标签的药水瓶：右键饮用，获得无限时长的特雷德基姆。 */
public final class Label13PotionItem extends Item {
    public Label13PotionItem(Properties settings) {
        super(settings);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
        ItemStack result = super.finishUsingItem(stack, world, user);
        if (!world.isClientSide) {
            user.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                GeneratedMod.TREDGIM, -1, 0, false, true, true));
            if (world instanceof ServerLevel serverWorld) {
                serverWorld.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH,
                    user.getX(), user.getY() + 1.0D, user.getZ(), 18,
                    0.25D, 0.35D, 0.25D, 0.02D);
            }
        }

        // useRemainder 会由 ItemStack.finishUsing 自动把空药瓶放回手里或背包；这里不重复插入。
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                               Consumer<Component> tooltip, TooltipFlag type) {
        // 备注只保留浇灌提示；饮用效果不再写在 tooltip 里。
        tooltip.accept(Component.translatable("item.hiromagic.label13_potion.pour_hint"));
        tooltip.accept(Component.translatable("item.hiromagic.label13_potion.pour_hint2"));
    }
}
