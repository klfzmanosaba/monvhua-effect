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
package cn.blockforge.generated.modc6a83298;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * 我们的两个按键绑定，正式注册进原版"控制"界面，玩家可以在 设置 → 按键绑定 里改：
 *  - WHEEL：打开魔法轮盘，默认键盘 V；
 *  - CAST ：释放魔法（原 H 按住施放 + 右键开关 + 鼠标侧键5 三条输入通道合并成的一个键），默认鼠标侧键5。
 *
 * 读取方式说明（为什么是"物理轮询当前绑定"而不是 binding.wasPressed()）：
 * 1.21.2 起原版把按键改成事件分发，KEY_TO_BINDINGS 里一个物理键只对应一个绑定；
 * 谁依赖事件驱动的 wasPressed/isPressed，谁的按键就会和同键的其他模组互相"抢"。
 * 我们因此不读事件状态，而是每 tick 按"用户当前绑定的物理键"直接轮询 GLFW：
 * 这样我们的键永远灵敏，且不吃别人的分发槽。
 * 配套地，KeyBindingSharedDispatchMixin 会把按键/鼠标事件补发给同键的其他所有绑定，
 * 保证我们注册了 V、侧键5 也不会让别的模组的同键失灵——两边都收得到，互不抢占。
 */
public final class HiromagicKeyBindings {
    public static final KeyMapping WHEEL;
    public static final KeyMapping CAST;

    static {
        // KeyBinding(翻译键, GLFW键码, 分类)：构造即登记进 KEYS_BY_ID，
        // KeyBindingHelper 再把它挂进原版选项界面与保存列表，玩家才能改键。
        WHEEL = KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.hiromagic.wheel", GLFW.GLFW_KEY_V, "key.hiromagic.category"));
        CAST = KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.hiromagic.cast", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_5, "key.hiromagic.category"));
    }

    private HiromagicKeyBindings() {
    }

    /** 在 onInitializeClient 里调用一次：把静态注册（进 设置→按键绑定）固定在初始化阶段完成。 */
    public static void touch() {
        String both = WHEEL.getName() + CAST.getName();
        if (both.isEmpty()) throw new IllegalStateException();
    }

    /** 轮盘键此刻是否按着（跟随玩家在控制界面里改的键）。 */
    public static boolean wheelHeld(Minecraft client) {
        return held(client, WHEEL);
    }

    /** 释放魔法键此刻是否按着（跟随玩家在控制界面里改的键）。 */
    public static boolean castHeld(Minecraft client) {
        return held(client, CAST);
    }

    /** 轮盘键（键盘绑定）命中某个按键事件吗——给轮盘界面吞重复事件、松手收尾用。 */
    public static boolean wheelMatches(int keyCode, int scanCode) {
        return !WHEEL.isUnbound() && WHEEL.matches(keyCode, scanCode);
    }

    /**
     * 取走释放魔法键的"按下事件"计数（可能一次 tick 内叠了好几次）。
     * 物理轮询负责"按着"的状态，事件计数兜住两次轮询之间完成的极快点按——
     * 配合 KeyBindingSharedDispatchMixin（同键事件人人有份），点了就一定收得到；
     * 每 tick 都消耗掉计数，界面里按的键不会被攒到关掉界面后才误触发。
     */
    public static boolean takeCastPress() {
        boolean hit = false;
        while (CAST.consumeClick()) {
            hit = true;
        }
        return hit;
    }

    private static boolean held(Minecraft client, KeyMapping binding) {
        if (client == null || client.getWindow() == null) return false;
        Window window = client.getWindow();
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(binding);
        // 原版把"未绑定"存成 (KEYSYM, -1)（InputUtil.UNKNOWN_KEY）。拿 -1 去 glfwGetKey，
        // GLFW 会当场报 "65539: Invalid key -1"——我们每 tick 轮询一次，日志就被刷爆。
        // 原版自己的 KeyBinding.updatePressedStates 同样专门排除 code == -1，这里对齐：
        // 任何负数键码一律当作"没按"，绝不送进 GLFW。
        if (key.getValue() < 0) return false;
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(window.getWindow(), key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window.getWindow(), key.getValue()) == GLFW.GLFW_PRESS;
            default -> binding.isDown(); // 扫描码类绑定（极少见）没法轮询，退回事件驱动的按住状态
        };
    }
}
