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

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 「染血」（血球 AOE 命中施加，30 秒）：移动速度 -15%。
 *
 * 减速修饰符走"注册给效果本体"的原版机制（构造器里 addAttributeModifier）：
 * 挂上效果自动带上减速，效果到期/被治愈/喝牛奶时原版自动摘除，绝不残留。
 * 上一版把清理挂在 onEntityRemoval 上——那个回调只在"生物本体消失"时才跑，
 * 30 秒自然到期根本不会经过它，减速会永久赖在被砸过的怪身上，测试时
 * 新旧效果搅在一起，这也是"染血没 AOE"错觉的一部分来源。
 *
 * 在原版机制之上，每 tick 再复查一次抑制条件（applyUpdateEffect）：
 * · 身上同时有「潮湿」（paoku 联动）→ 临时摘掉染血的减速（潮湿自己照常生效）；
 * · 施法者开着「避水术」→ 减速同样摘掉（双保险，正常情况效果根本挂不上来）；
 * · 潮湿中途过期/被洗掉 → 下一 tick 原样补回，全程自动来回切换。
 * 补回只在"当前没挂"时进行（1.21.8 起重复挂同 ID 修饰符会直接炸服务端），
 * 只认自己的 ID，不碰别的模组挂上去的修饰符。
 */
public final class BloodStainedStatusEffect extends MobEffect {
    public static final ResourceLocation SPEED_MODIFIER_ID =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "blood_stained_speed");
    private static final double SLOWNESS = -0.15;

    public BloodStainedStatusEffect() {
        super(MobEffectCategory.HARMFUL, 0x8A1010);
        // 注册给效果本体：施加时自动挂、到期/解除时原版自动摘（含牛奶、含实体移除）
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID,
            SLOWNESS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean applyEffectTick(ServerLevel world, LivingEntity entity, int amplifier) {
        // 恒返回 true：返回 false 会被当成"效果结算失败"提前结束（特雷德基姆同款坑）。
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return true;
        boolean suppress = MoistBridge.has(entity) || LiquidControlSystem.isAvoidWaterActive(entity);
        if (suppress) {
            speed.removeModifier(SPEED_MODIFIER_ID);
        } else if (!speed.hasModifier(SPEED_MODIFIER_ID)) {
            speed.addTransientModifier(new AttributeModifier(
                SPEED_MODIFIER_ID, SLOWNESS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int remainingDuration, int amplifier) {
        // 每 tick 都要复查"潮湿在不在"，不能按 25 tick 的默认节流跑。
        return true;
    }
}
