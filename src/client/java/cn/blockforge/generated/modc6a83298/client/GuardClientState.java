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

import cn.blockforge.generated.modc6a83298.GuardStatePayload;
import cn.blockforge.generated.modc6a83298.GuardTargetsPayload;
import cn.blockforge.generated.modc6a83298.PerceptionTargetsPayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;

/**
 * "看守"魔法的客户端状态。
 * 能力四"监管"的目标标记直接复用感知能力一那套紫色方块管线（PerceptionClientState.renderMarkersFrom），
 * 但清单、开关、冷却都是看守自己的一套——不碰感知的能量，也不受感知标签影响。
 */
public final class GuardClientState {
    /** 监管扫到的玩家（全部按"紫框标记"处理，视觉与感知能力一完全一致）。 */
    private static final List<PerceptionClientState.Target> TARGETS = new ArrayList<>();

    private static boolean allowed;
    private static int reason;
    private static boolean silenced;
    private static int selected = 1;
    private static int activeMask;
    private static int cooldown3Seconds;
    private static int cooldown4Seconds;
    private static int active3Seconds;
    private static int active4Seconds;

    private GuardClientState() {
    }

    // ---------------------------------------------------------------- 服务端同步入口

    public static void applyState(GuardStatePayload payload) {
        allowed = payload.allowed();
        reason = payload.reason();
        silenced = payload.silenced();
        selected = Math.min(Math.max(payload.selected(), 1), 4);
        activeMask = payload.activeMask();
        cooldown3Seconds = Math.max(0, payload.cooldown3Seconds());
        cooldown4Seconds = Math.max(0, payload.cooldown4Seconds());
        active3Seconds = Math.max(0, payload.active3Seconds());
        active4Seconds = Math.max(0, payload.active4Seconds());
    }

    public static void applyTargets(GuardTargetsPayload payload) {
        TARGETS.clear();
        int size = Math.min(payload.entityIds().length, payload.xs().length);
        size = Math.min(size, payload.ys().length);
        size = Math.min(size, payload.zs().length);
        for (int i = 0; i < size; i++) {
            TARGETS.add(new PerceptionClientState.Target(payload.entityIds()[i], payload.xs()[i],
                payload.ys()[i], payload.zs()[i], PerceptionTargetsPayload.FLAG_MARKER));
        }
    }

    /** 退出世界/换档：清干净，不带进别的存档。 */
    public static void reset() {
        TARGETS.clear();
        activeMask = 0;
        allowed = false;
        silenced = false;
        cooldown3Seconds = 0;
        cooldown4Seconds = 0;
        active3Seconds = 0;
        active4Seconds = 0;
    }

    // ---------------------------------------------------------------- 状态查询（轮盘 / HUD）

    public static boolean isAllowed() {
        return allowed;
    }

    public static int reason() {
        return reason;
    }

    /** 被沉默（看守被沉默只暂停被动生命恢复，主动技能照用——HUD 显示一行小字提醒）。 */
    public static boolean isSilenced() {
        return silenced;
    }

    public static int selected() {
        return selected;
    }

    /** 轮盘选完立刻本地更新选中项：紧接着的开关包用本地值，不等服务端回包（回包会再校正）。 */
    public static void localSelect(int ability) {
        if (ability >= 1 && ability <= 4) selected = ability;
    }

    public static boolean isActive(int ability) {
        return ability >= 1 && ability <= 4 && (activeMask & (1 << ability)) != 0;
    }

    public static boolean hasAnyActive() {
        return activeMask != 0;
    }

    public static int cooldownSeconds(int ability) {
        return ability == 3 ? cooldown3Seconds : ability == 4 ? cooldown4Seconds : 0;
    }

    public static int activeSeconds(int ability) {
        return ability == 3 ? active3Seconds : ability == 4 ? active4Seconds : 0;
    }

    // ---------------------------------------------------------------- 每客户端 tick：世界失效时清空

    public static void tick(Minecraft client) {
        if (client.level == null) TARGETS.clear();
    }

    // ---------------------------------------------------------------- 世界渲染：监管紫框

    public static void renderWorld(WorldRenderContext context) {
        if (TARGETS.isEmpty() || !isActive(4)) return;
        PerceptionClientState.renderMarkersFrom(context, TARGETS);
    }
}
