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

import cn.blockforge.generated.modc6a83298.FloatStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * "漂浮"魔法的客户端状态：一切以服务端 FloatStatePayload 为准，这里只做缓存与绘制。
 *
 * 能量条用手绘的"云蓝天际"风格：深色底槽 + 天蓝渐变水体，回满时收口发亮；
 * 用户如果哪天给了正式的能量条贴图（像感知那只眼睛 logo 那样），把
 * renderEnergyBar 换成贴图绘制即可，其他逻辑不用动。
 */
public final class FloatClientState {
    private static boolean allowed;
    private static int reason;
    private static boolean active;
    private static int energy = 1000;
    private static int energyMax = 1000;
    private static boolean depleted;
    private static int costPerSecond;
    private static int speedPercent = 10;
    private static int regenPerSecond = 100;
    private static boolean fullAccess;
    private static int selected = 1;
    private static boolean ascendActive;
    private static boolean descendActive;

    private FloatClientState() {
    }

    // ---------------------------------------------------------------- 服务端同步入口

    public static void applyState(FloatStatePayload payload) {
        allowed = payload.allowed();
        reason = payload.reason();
        active = payload.active();
        energyMax = Math.max(1, payload.energyMax());
        energy = Mth.clamp(payload.energy(), 0, energyMax);
        depleted = payload.depleted();
        costPerSecond = Math.max(0, payload.costPerSecond());
        speedPercent = Math.max(0, payload.speedPercent());
        regenPerSecond = Math.max(0, payload.regenPerSecond());
        fullAccess = payload.fullAccess();
        selected = Mth.clamp(payload.selected(), 1, 5);
        ascendActive = payload.ascendActive();
        descendActive = payload.descendActive();
    }

    /** 退出世界/换档：清干净，不带进别的存档。 */
    public static void reset() {
        allowed = false;
        reason = 0;
        active = false;
        energy = 1000;
        energyMax = 1000;
        depleted = false;
        costPerSecond = 0;
        speedPercent = 10;
        fullAccess = false;
        selected = 1;
        ascendActive = false;
        descendActive = false;
    }

    /** 轮盘里当场记下选中档位，不等服务端回包（回包会再校正）。 */
    public static void localSelect(int ability) {
        if (ability >= 1 && ability <= 5) selected = ability;
    }

    /** 该档位在轮盘里是否可选：一永远可（能开轮盘就说明有标签）；二/三未构思；四/五需 MonvhuaFull。 */
    public static boolean isUnlocked(int ability) {
        return switch (ability) {
            case 1 -> true;
            case 4, 5 -> fullAccess;
            default -> false;
        };
    }

    /** 分档开关状态（轮盘"开启"光晕用）：五在落场冲击期间也算开着。 */
    public static boolean isActive(int ability) {
        return switch (ability) {
            case 1 -> active;
            case 4 -> ascendActive;
            case 5 -> descendActive;
            default -> false;
        };
    }

    public static boolean hasFull() {
        return fullAccess;
    }

    public static int selected() {
        return selected;
    }

    public static boolean isAscendActive() {
        return ascendActive;
    }

    public static boolean isDescendActive() {
        return descendActive;
    }

    // ---------------------------------------------------------------- 状态查询（轮盘 / HUD）

    public static boolean isAllowed() {
        return allowed;
    }

    public static int reason() {
        return reason;
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isDepleted() {
        return depleted;
    }

    public static int energy() {
        return energy;
    }

    public static int energyMax() {
        return energyMax;
    }

    /** 本档每秒消耗（0 = MonvhuaFull 不耗能量）；只在真正飞行时才按这个速度扣。 */
    public static int costPerSecond() {
        return costPerSecond;
    }

    /** 本档垂直飞行速度（创造 = 100%，MonvhuaFull = 120%）；水平飞行不受影响。 */
    public static int speedPercent() {
        return speedPercent;
    }

    // ---------------------------------------------------------------- HUD：能量条

    /**
     * 屏幕左下角的漂浮能量条：天蓝水体从左往右涨，耗尽时整条压成暗红。
     * 按用户要求：条子周围一个字都不写（能量数值、耗尽警示、扣能/回复数字全撤），
     * 状态直接看颜色——蓝色=有余量，暗红=耗尽。
     */
    public static void renderEnergyBar(GuiGraphics context, Minecraft client) {
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        int barWidth = Math.min(120, Math.max(96, width / 8));
        int barHeight = 8;
        int x = 6;
        int y = height - 46;
        float ratio = Mth.clamp(energy / (float) energyMax, 0.0f, 1.0f);
        int filled = Math.round(barWidth * ratio);

        // 外框：深色描边 + 半透明底槽，任何光影/背景下都看得清
        context.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xE0102028);
        context.fill(x, y, x + barWidth, y + barHeight, 0x801A2A36);
        // 顶部细高光，模拟玻璃罩的反光
        context.fill(x, y, x + barWidth, y + 1, 0x33FFFFFF);

        if (depleted) {
            // 耗尽态：整条压成暗红斜纹警示色（不写字）
            context.fill(x, y, x + barWidth, y + barHeight, 0x66FF5A5A);
            return;
        }
        // 能量水：天蓝渐变（上亮下深），回满时右端收口发白
        if (filled > 0) {
            int top = 0xFF8AD8FF;
            int bottom = 0xFF2A7FC2;
            context.fill(x, y, x + filled, y + barHeight / 2, top);
            context.fill(x, y + barHeight / 2, x + filled, y + barHeight, bottom);
            context.fill(x + filled - 1, y, x + filled, y + barHeight, 0xFFD8F4FF);
        }
        // 刻度感：每 1/4 一根分隔细线
        for (int i = 1; i < 4; i++) {
            int tickX = x + barWidth * i / 4;
            context.fill(tickX, y, tickX + 1, y + barHeight, 0x40102028);
        }
    }
}
