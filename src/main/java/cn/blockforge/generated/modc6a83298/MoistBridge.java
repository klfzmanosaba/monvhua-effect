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

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * 「潮湿」联动桥（paoku 模组的效果，接口细节用户后续会给）。
 *
 * 现在按"软联动"实现：在状态效果注册表里按候选 ID 找潮湿效果，
 * 找到就用、找不到就整体静默跳过——没有 paoku 模组时，水球照扔、粒子照爆，
 * 只是不挂潮湿，本模组其余功能完全不受影响。
 * 等用户给了正式调用接口，只需要把 CANDIDATES 换成真实 ID（或改这里的实现），
 * 其余调用点（浸染施加、避水术豁免、染血减速抑制）不用动。
 */
public final class MoistBridge {
    /** 候选效果 ID：拿到 paoku 正式接口后在这里补真实 ID 即可。 */
    private static final String[] CANDIDATES = {
        "paoku:moist",
        "paoku:moisture",
        "paoku:soggy",
        "paoku:shichi",
        "paoku:chaoshi",
    };

    /** 解析到的效果（null = 联动模组不在场/还没加载）。注册表是动态的，所以每次轻量重查。 */
    private static Holder<MobEffect> cached;
    private static ResourceLocation cachedId;

    private MoistBridge() {
    }

    /** 潮湿效果本体；找不到返回 null（调用方必须容忍 null）。 */
    public static Holder<MobEffect> effect() {
        if (cached != null && BuiltInRegistries.MOB_EFFECT.containsKey(cachedId)) return cached;
        cached = null;
        cachedId = null;
        for (String candidate : CANDIDATES) {
            ResourceLocation id = ResourceLocation.tryParse(candidate);
            if (id == null) continue;
            MobEffect effect = BuiltInRegistries.MOB_EFFECT.getValue(id);
            if (effect == null || effect == BuiltInRegistries.MOB_EFFECT.getValue(ResourceLocation.fromNamespaceAndPath("minecraft", "air"))) continue;
            cached = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect);
            cachedId = id;
            return cached;
        }
        return null;
    }

    /** 这个效果实例是不是"潮湿"（避水术拦截施加时用）。 */
    public static boolean isMoist(Holder<MobEffect> entry) {
        Holder<MobEffect> moist = effect();
        return moist != null && entry != null && moist.value() == entry.value();
    }

    /** 目标身上是否挂着潮湿（染血的减速抑制、避水术的净化判定）。 */
    public static boolean has(LivingEntity entity) {
        Holder<MobEffect> moist = effect();
        return moist != null && entity.hasEffect(moist);
    }

    /** 给目标挂潮湿（ticks 时长、amplifier 等级）；联动模组不在场时静默跳过。 */
    public static void apply(LivingEntity entity, int ticks, int amplifier) {
        Holder<MobEffect> moist = effect();
        if (moist == null) return;
        entity.addEffect(new MobEffectInstance(moist, ticks, amplifier, false, true));
    }

    /** 摘掉潮湿（避水术开启时净化自身用）。 */
    public static void remove(LivingEntity entity) {
        Holder<MobEffect> moist = effect();
        if (moist != null) entity.removeEffect(moist);
    }
}
