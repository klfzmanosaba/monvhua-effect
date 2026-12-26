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
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 能量条画在聊天框"下面"（客户端）。
 *
 * 1.21.8 的界面绘制是分层攒批的：原版每帧 InGameHud.render 里，画聊天之前
 * renderChat 会先调用 DrawContext.createNewRootLayer() 单开一个图层，
 * 后开的图层整层盖在先开的图层上面；而 Fabric 的 HudRenderCallback 注入在
 * InGameHud.render 的 TAIL——能量条提交得太晚，整层压在聊天框上，聊天消息
 * 全被条子挡住。这里把能量条改挂到 renderChat 的 HEAD（原版开聊天图层之前）：
 * 条子落在"主 HUD"那一层，聊天框图层随后才开，天然盖在条子上面——
 * 聊天打开、刷屏、平时滚动，能量条都在聊天之下，位置本身不变。
 *
 * 附带效果：按 F1 隐藏整个 HUD 时能量条跟着隐藏（与聊天框同进退）；
 * HUD 正常显示时，无论聊天开没开，条子照常可见。
 */
@Mixin(Gui.class)
public final class InGameHudEnergyBarMixin {

    @Inject(method = "renderChat(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"))
    private void hiromagic$energyBarsBelowChat(GuiGraphics context, DeltaTracker tickCounter, CallbackInfo ci) {
        // 主菜单/快照预览等没有玩家的场景也会走到这里，renderEnergyBarsBelowChat 内部自会跳过；
        // 再包一层保险：画条子出了任何岔子都吞掉，绝不带崩原版聊天与 HUD。
        GeneratedModClient.renderEnergyBarsBelowChat(context);
    }
}
