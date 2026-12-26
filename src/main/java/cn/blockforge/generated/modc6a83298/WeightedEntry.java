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

import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;

/**
 * 召唤池里的一条配置：一种生物 + 它的权重。
 *
 * 权重的本质是"份数"，不是百分比：玩家填 10 和 30，意思是总共 40 份里
 * 这个生物占 10 份。所以填任意整数都行，界面里的"概率"只是按当前总权重
 * 换算出来的显示值（见 {@link #probability}），改不了、也不用改。
 */
public final class WeightedEntry {
    /** 抽中的生物类型；注册 ID 在服务端已校验存在，所以这里可能指向别的模组的生物。 */
    public final EntityType<?> type;
    /** 该生物的份数，最小 1（服务端规整过，界面也保证不会写 0 或负数）。 */
    public final int weight;

    public WeightedEntry(EntityType<?> type, int weight) {
        this.type = type;
        this.weight = Math.max(1, weight);
    }

    public EntityType<?> getType() {
        return type;
    }

    /** 所有份数加起来，抽取和换算百分比都要用它。 */
    public static int totalWeight(List<WeightedEntry> entries) {
        int total = 0;
        for (WeightedEntry entry : entries) total += entry.weight;
        return total;
    }

    /**
     * 按权重抽一只：先在 [0, totalWeight) 里取随机整数，再从头逐条减份数，
     * 减成负数的那一条就是结果。总权重 <= 0 时返回 null，不做除以零的傻事。
     */
    public static WeightedEntry pick(List<WeightedEntry> entries, RandomSource random) {
        int total = totalWeight(entries);
        if (total <= 0 || entries.isEmpty()) return null;
        int randomValue = random.nextInt(total);
        for (WeightedEntry entry : entries) {
            randomValue -= entry.weight;
            if (randomValue < 0) return entry;
        }
        return entries.get(entries.size() - 1); // 理论上到不了这里，兜个底
    }

    /** 某条份数实际被抽中的百分比，保留一位小数，给 GUI 实时显示用。 */
    public static String probability(WeightedEntry entry, int totalWeight) {
        if (totalWeight <= 0) return "--";
        return String.format("%.1f%%", (entry.weight * 100.0) / totalWeight);
    }

    /** 同上，但直接给份数和总份数（界面里的副本数据只有数字，没有类型）。 */
    public static String probability(int weight, int totalWeight) {
        if (totalWeight <= 0) return "--";
        return String.format("%.1f%%", (weight * 100.0) / totalWeight);
    }
}
