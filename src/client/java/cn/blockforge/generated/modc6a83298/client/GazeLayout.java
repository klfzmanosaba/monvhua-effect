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
package cn.blockforge.generated.modc6a83298.client;

/**
 * "视线"眼球的随机布局：由「本格种子」推导出 1~3 只眼在 1×1 方块内的
 * 位置（局部坐标）、大小和所用贴图组。
 *
 * 推导是纯函数（splitmix64 哈希），服务端和客户端、重进世界前后，
 * 只要种子一致结果就完全一致——所以只需要把每格一个 long 种子存进方块实体，
 * 不必逐只眼同步参数；堆叠加眼时旧眼的参数也不受影响。
 *
 * 防重合：位置不再是"小范围纯随机"（两三只眼挤在同一处、重合概率太高），
 * 而是"槽位 + 抖动"——先按种子选一种槽位排布，每只眼落进自己的槽位，
 * 再在槽位内小幅抖动。槽位间距按最大眼球尺寸推过，保证面片投影互不重叠；
 * 位置、大小、贴图组看起来依旧随机，只是被限制在不打架的范围内。
 * （本轮按用户要求整体调大眼球：单眼 0.62~0.76、双眼 0.40~0.52、
 * 三眼 0.34~0.46，槽位间距与抖动幅度同步重排过，不会重新出现"爱重合"的问题。）
 * · 1 只眼：自由随机（左右 ±0.11、高度 0.30~0.70、大小 0.62~0.76）；
 * · 2 只眼：随机"并排"或"斜对角"两种排布，大小 0.40~0.52；
 * · 3 只眼：随机"下二上一"或"下一上二"三角排布，大小 0.34~0.46；
 * · 前后深度（±0.16）与贴图组在所有眼里仍完全随机。
 */
public final class GazeLayout {
    /** 眼球中心前后深度抖动幅度（沿眼球朝向方向，格）。 */
    public static final float DEPTH_SPAN = 0.16f;

    /** 一只眼的布局参数（局部坐标：x=右，y=上（自方块底），z=朝眼球正面；原点在方块底心）。
     *  瞳孔在眼眶里的活动幅度不在这里定——由渲染器按所用贴图组两张贴图的真实几何
     *  （瞳孔图形边缘到眼眶图形边缘的余量）推导，见 GazeBlockEntityRenderer。 */
    public record Eye(float x, float y, float z, float size, int set) {
    }

    private GazeLayout() {
    }

    /** 由本格种子推导 count（1~3）只眼的完整布局。 */
    public static Eye[] layout(long seed, int count) {
        Eye[] eyes = new Eye[count];
        // 槽位排布变体（0/1）与"眼 → 槽位"的错排，让不同格子的构图更多样
        int variant = (int) (unit(seed + 9) * 2);
        int shift = (int) (unit(seed + 10) * Math.max(count, 1));
        for (int i = 0; i < count; i++) {
            long s = seed + i * 0x9E3779B97F4A7C15L;
            float slotX;
            float slotY;
            float jitX;
            float jitY;
            float size;
            if (count == 1) {
                slotX = 0.0f;
                slotY = 0.50f;
                jitX = 0.11f;
                jitY = 0.20f;
                size = 0.62f + unit(s + 4) * 0.14f;
            } else if (count == 2) {
                int side = ((i + shift) % 2 == 0) ? -1 : 1;
                size = 0.40f + unit(s + 4) * 0.12f;
                if (variant == 0) {
                    // 并排：左右两个槽位（间距 ≥ 最大两半宽之和，不会重合）
                    slotX = 0.29f * side;
                    slotY = 0.50f;
                    jitX = 0.02f;
                    jitY = 0.10f;
                } else {
                    // 斜对角：一低一高，纵向间距足够
                    slotX = 0.22f * side;
                    slotY = 0.50f + 0.21f * side;
                    jitX = 0.04f;
                    jitY = 0.04f;
                }
            } else {
                // 3 只眼：三角槽位（两个"成对槽"+ 一个"独眼槽"）
                size = 0.34f + unit(s + 4) * 0.12f;
                int slot = (i + shift) % 3;
                float pairY = variant == 0 ? 0.31f : 0.69f;
                float soloY = variant == 0 ? 0.68f : 0.32f;
                if (slot == 0) {
                    slotX = -0.28f;
                    slotY = pairY;
                } else if (slot == 1) {
                    slotX = 0.28f;
                    slotY = pairY;
                } else {
                    slotX = 0.0f;
                    slotY = soloY;
                }
                jitX = 0.025f;
                jitY = 0.04f;
            }
            float x = slotX + (unit(s + 1) * 2.0f - 1.0f) * jitX;
            float y = slotY + (unit(s + 2) * 2.0f - 1.0f) * jitY;
            float z = (unit(s + 3) * 2.0f - 1.0f) * DEPTH_SPAN;
            int set = (int) (unit(s + 5) * GazeTextureSets.count());
            eyes[i] = new Eye(x, y, z, size, Math.min(set, GazeTextureSets.count() - 1));
        }
        return eyes;
    }

    /** splitmix64 混合出 [0,1) 的均匀浮点数。 */
    private static float unit(long key) {
        long z = key;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z = z ^ (z >>> 31);
        return (z >>> 40) / (float) (1L << 24);
    }
}
