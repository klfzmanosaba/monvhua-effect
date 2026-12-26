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
package cn.blockforge.generated.modc6a83298.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import net.minecraft.client.KeyMapping;

/**
 * 同键共享分发：把按键/鼠标事件补发给"绑定了同一个物理键"的其他所有 KeyBinding。
 *
 * 背景：1.21.2 起原版把按键改成事件分发（Keyboard.onKey / Mouse.onMouse 都只查
 * KeyBinding.KEY_TO_BINDINGS 这一个"物理键 → 唯一绑定"的映射，后注册者占槽）。
 * 一个整合包里只要两个模组绑了同一个键（比如都用 V 或都用鼠标侧键5），
 * 没抢到槽的那个模组就再也收不到按下事件——这就是"抢拦截"的兼容问题。
 *
 * 我们在控制界面里正式注册了"打开轮盘（默认V）/释放魔法（默认侧键5）"两个绑定，
 * 占槽风险随之而来，所以这里在原版分发之后把同一事件补发给其余同键绑定：
 * 按下计数（wasPressed）与按住状态（isPressed）两边都收得到，谁也不抢谁的。
 * 这正是 1.21.2 之前原版本来的行为，等于把"多模组共键"的能力还给了整个整合包。
 */
@Mixin(KeyMapping.class)
public abstract class KeyBindingSharedDispatchMixin {

    @Shadow
    @Final
    private static Map<InputConstants.Key, KeyMapping> MAP;

    @Shadow
    @Final
    private static Map<String, KeyMapping> ALL;

    /** 按下事件：原版只给占槽绑定计数，这里补发其余同键绑定。 */
    @Inject(method = "click", at = @At("TAIL"))
    private static void hiromagic$sharePress(InputConstants.Key key, CallbackInfo ci) {
        KeyMapping owner = MAP.get(key);
        for (KeyMapping binding : ALL.values()) {
            if (binding == owner || !hiromagic$matches(binding, key)) continue;
            KeyBindingPressAccess access = (KeyBindingPressAccess) (Object) binding;
            access.hiromagic$setTimesPressed(access.hiromagic$getTimesPressed() + 1);
        }
    }

    /** 按住/松开状态：原版只设占槽绑定，这里补发其余同键绑定。 */
    @Inject(method = "set", at = @At("TAIL"))
    private static void hiromagic$shareState(InputConstants.Key key, boolean pressed, CallbackInfo ci) {
        KeyMapping owner = MAP.get(key);
        for (KeyMapping binding : ALL.values()) {
            if (binding == owner || !hiromagic$matches(binding, key)) continue;
            binding.setDown(pressed);
        }
    }

    /** 这个绑定当前是否恰好绑在 key 这个物理键/鼠标键上（用公开匹配方法，不碰别人的私有字段）。 */
    private static boolean hiromagic$matches(KeyMapping binding, InputConstants.Key key) {
        return switch (key.getType()) {
            case MOUSE -> binding.matchesMouse(key.getValue());
            case KEYSYM -> binding.matches(key.getValue(), -1);
            default -> false;
        };
    }
}
