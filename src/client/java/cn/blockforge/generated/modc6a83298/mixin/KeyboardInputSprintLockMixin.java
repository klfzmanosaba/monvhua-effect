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
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 过载冷却（15 秒）期间的疾跑封锁。
 *
 * 1.21.5 起玩家移动改由"输入标志"驱动：KeyboardInput.tick() 每 tick 从按键/双击
 * 计算出 playerInput，之后的本地疾跑判定和发往服务端的输入包全部读它。
 * 在这个源头把 sprint 标志摘掉，客户端预测、服务端模拟、他人看到的三份结果一致，
 * 不需要注册任何按键绑定，也不影响其他模组的键。
 */
@Mixin(net.minecraft.client.player.KeyboardInput.class)
public abstract class KeyboardInputSprintLockMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void hiromagic$lockSprint(CallbackInfo ci) {
        if (!GeneratedModClient.isSprintLocked()) return;
        Input current = this.keyPresses;
        if (current != null && current.sprint()) {
            this.keyPresses = new Input(
                current.forward(), current.backward(), current.left(), current.right(),
                current.jump(), current.shift(), false);
        }
    }
}
