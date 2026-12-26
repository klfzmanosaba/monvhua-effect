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

package cn.blockforge.generated.modc6a83298.mixin;

import cn.blockforge.generated.modc6a83298.GeneratedModClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 过载冷却（15 秒）期间疾跑封锁的权威侧。
 *
 * <p>只清除 KeyboardInput 的 sprint 标志还不够：1.21.8 的 ClientPlayerEntity.tickMovement
 * 还会通过"双击前进键"（ticksLeftToDoubleTapSprint）启动疾跑，而且已经开始疾跑的人
 * 在冷却开始的瞬间不会自动停下（shouldStopSprinting 不看疾跑键）。
 *
 * <p>这里在本地玩家输入刷新之后、疾跑判定之前：
 *   1. 把双击启动疾跑的倒计时清零；
 *   2. 再剥离一次输入里的 sprint 标志（兼容非 KeyboardInput 的输入源）；
 *   3. 已处于疾跑状态就立即 setSprinting(false)。
 * 这样本地预测、移动速度属性与发往服务端的输入包都不会在冷却期间使用疾跑。
 */
@Mixin(LocalPlayer.class)
public abstract class ClientPlayerSprintLockMixin {

    @Shadow protected int sprintTriggerTime;

    @Shadow public ClientInput input;

    @Inject(
        method = "aiStep",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V", shift = At.Shift.AFTER))
    private void hiromagic$hardLockSprint(CallbackInfo ci) {
        if (!GeneratedModClient.isSprintLocked()) return;
        this.sprintTriggerTime = 0;
        ClientInput in = this.input;
        if (in != null) {
            Input current = in.keyPresses;
            if (current != null && current.sprint()) {
                in.keyPresses = new Input(
                    current.forward(), current.backward(), current.left(), current.right(),
                    current.jump(), current.shift(), false);
            }
        }
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (self.isSprinting()) self.setSprinting(false);
    }
}
