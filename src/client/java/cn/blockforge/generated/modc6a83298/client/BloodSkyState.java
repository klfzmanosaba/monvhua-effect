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

package cn.blockforge.generated.modc6a83298.client;

import net.minecraft.util.Mth;

/**
 * 血色天的客户端本地动画状态（灭世魔女·技能一）。
 * 服务端只在相位变化时发一条 BloodSkyPayload（源点 + 两条曲线的起终点 + 时长），
 * 这里按纳秒时间插值：
 *  - coverage：血色从"信标插入天空的点"沿天穹向外扩散的角进度（0~1，1=整片天空）；
 *  - intensity：血色整体浓度（关闭时扩散停在原地、浓度淡出 = 消散）。
 * BloodSkyDome 每帧读它画血色天穹，FogRendererMixin 读 horizonTint() 染地平线/雾。
 */
public final class BloodSkyState {
    /** 血红目标色：偏暗的诡异深红，夜里看也不会亮得刺眼，但足够"灭世"。 */
    public static final float BLOOD_R = 0.62f;
    public static final float BLOOD_G = 0.06f;
    public static final float BLOOD_B = 0.10f;
    /** 扩散前锋的高亮色：污染边界上那条更亮的血线。 */
    public static final float EDGE_R = 0.95f;
    public static final float EDGE_G = 0.22f;
    public static final float EDGE_B = 0.26f;

    private static float startCoverage;
    private static float targetCoverage;
    private static float startIntensity;
    private static float targetIntensity;
    private static long startNanos;
    private static long durationNanos;

    private static double originX;
    private static double originY;
    private static double originZ;
    private static boolean hasOrigin;

    private BloodSkyState() {
    }

    public static void set(double ox, double oy, double oz, boolean origin,
                           float sc, float tc, float si, float ti, long millis) {
        startCoverage = Mth.clamp(sc, 0f, 1f);
        targetCoverage = Mth.clamp(tc, 0f, 1f);
        startIntensity = Mth.clamp(si, 0f, 1f);
        targetIntensity = Mth.clamp(ti, 0f, 1f);
        durationNanos = Math.max(0L, millis) * 1_000_000L;
        startNanos = System.nanoTime();
        originX = ox;
        originY = oy;
        originZ = oz;
        hasOrigin = origin;
    }

    /** 当前帧的扩散角进度 0~1（1 = 血色已扫过整个天穹）。 */
    public static float currentCoverage() {
        return sample(startCoverage, targetCoverage);
    }

    /** 当前帧的血色浓度 0~1。 */
    public static float currentIntensity() {
        return sample(startIntensity, targetIntensity);
    }

    /**
     * 地平线/雾的染色系数：血色还没漫到地平线（coverage≈0.5）前别染雾，
     * 否则扩散刚起步、头顶还没红几块，地面就先被"预告"糊住了。
     */
    public static float horizonTint() {
        float intensity = currentIntensity();
        if (intensity <= 0.002f) return 0f;
        return intensity * Mth.clamp((currentCoverage() - 0.28f) / 0.34f, 0f, 1f);
    }

    public static boolean hasOrigin() {
        return hasOrigin;
    }

    public static double originX() { return originX; }
    public static double originY() { return originY; }
    public static double originZ() { return originZ; }

    public static void reset() {
        startCoverage = 0f;
        targetCoverage = 0f;
        startIntensity = 0f;
        targetIntensity = 0f;
        durationNanos = 0L;
        hasOrigin = false;
    }

    private static float sample(float start, float target) {
        if (durationNanos <= 0L) return target;
        long elapsed = System.nanoTime() - startNanos;
        if (elapsed >= durationNanos) return target;
        return start + (target - start) * (elapsed / (float) durationNanos);
    }
}
