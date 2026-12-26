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

import cn.blockforge.generated.modc6a83298.LiquidStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * "液体操控"魔法的客户端状态：一切以服务端 LiquidStatePayload 为准，这里只做缓存与绘制。
 *
 * 充能条画两条（用户要求：水充能=水蓝、血充能=血红），叠在左下角，
 * 与漂浮能量条同一套"深色底槽 + 渐变液体 + 收口高光"的手绘风格。
 * walkOnWater（避水术生效）由 mixin 在客户端玩家移动里消费。
 */
public final class LiquidClientState {
    private static boolean allowed;
    private static int reason;
    private static int selected = 1;
    private static int water;
    private static int blood;
    private static int cap = 100;
    private static int activeMask;
    private static int unlockedMask = 0b111110;
    private static boolean walkOnWater;
    /** 落笔成画蓄力进度（tick，0=没在蓄；服务端同步，蓄满=20）。 */
    private static int paintCharge;

    private LiquidClientState() {
    }

    public static void applyState(LiquidStatePayload payload) {
        allowed = payload.allowed();
        reason = payload.reason();
        selected = Mth.clamp(payload.selected(), 1, 5);
        cap = Math.max(1, payload.cap());
        water = Mth.clamp(payload.water(), 0, cap);
        blood = Mth.clamp(payload.blood(), 0, cap);
        activeMask = payload.activeMask();
        unlockedMask = payload.unlockedMask();
        walkOnWater = payload.walkOnWater();
        paintCharge = Math.max(0, payload.paintCharge());
    }

    public static void reset() {
        allowed = false;
        reason = 0;
        selected = 1;
        water = 0;
        blood = 0;
        cap = 100;
        activeMask = 0;
        unlockedMask = 0b111110;
        walkOnWater = false;
        paintCharge = 0;
    }

    /** 轮盘里当场记下选中档位，不等服务端回包（回包会再校正）。 */
    public static void localSelect(int ability) {
        if (ability >= 1 && ability <= 5) selected = ability;
    }

    public static boolean isAllowed() {
        return allowed;
    }

    public static int reason() {
        return reason;
    }

    public static int selected() {
        return selected;
    }

    public static boolean isActive(int ability) {
        return (activeMask & (1 << ability)) != 0;
    }

    public static boolean isUnlocked(int ability) {
        return ability >= 1 && ability <= 5 && (unlockedMask & (1 << ability)) != 0;
    }

    public static int water() {
        return water;
    }

    public static int blood() {
        return blood;
    }

    public static int cap() {
        return cap;
    }

    /** 避水术生效中：客户端水面行走物理的总开关。 */
    public static boolean canWalkOnWater() {
        return allowed && walkOnWater;
    }

    /** 落笔成画此刻是否在蓄力（进度条是否要画）。 */
    public static boolean isPaintCharging() {
        return paintCharge > 0;
    }

    /** 蓄力进度 0..20（20=蓄满，松手即画）。 */
    public static int paintCharge() {
        return paintCharge;
    }

    // ---------------------------------------------------------------- HUD：双充能条

    /**
     * 左下角两条充能条：上条水蓝（水充能）、下条血红（血充能）。
     * 与漂浮能量条同款风格：深色描边 + 半透明底槽 + 渐变液体 + 右端收口高光；
     * 到顶时整条收口发白，一眼能看出"吸满了"。
     * 纵向排在漂浮能量条（height-46）下方：-36 水条、-26 血条，两边同开不打架。
     */
    public static void renderChargeBars(GuiGraphics context, Minecraft client) {
        int height = client.getWindow().getGuiScaledHeight();
        renderBar(context, water, cap, 6, height - 36, 0xFF7FD8FF, 0xFF2A6FC2, 0xFFD8F0FF);
        renderBar(context, blood, cap, 6, height - 26, 0xFFE06060, 0xFF7A0E12, 0xFFFFD8D8);
    }

    private static void renderBar(GuiGraphics context, int value, int cap, int x, int y,
                                  int topColor, int bottomColor, int fullColor) {
        int barWidth = Math.min(120, Math.max(96, context.guiWidth() / 8));
        int barHeight = 8;
        float ratio = Mth.clamp(value / (float) Math.max(1, cap), 0.0f, 1.0f);
        int filled = Math.round(barWidth * ratio);

        context.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xE0101820);
        context.fill(x, y, x + barWidth, y + barHeight, 0x80181E28);
        context.fill(x, y, x + barWidth, y + 1, 0x33FFFFFF);

        if (filled > 0) {
            context.fill(x, y, x + filled, y + barHeight / 2, topColor);
            context.fill(x, y + barHeight / 2, x + filled, y + barHeight, bottomColor);
            // 收口：满时发白，未满时保持本色的亮端
            context.fill(x + filled - 1, y, x + filled, y + barHeight,
                value >= cap ? fullColor : topColor);
        }
        for (int i = 1; i < 4; i++) {
            int tickX = x + barWidth * i / 4;
            context.fill(tickX, y, tickX + 1, y + barHeight, 0x40101820);
        }
    }
}
