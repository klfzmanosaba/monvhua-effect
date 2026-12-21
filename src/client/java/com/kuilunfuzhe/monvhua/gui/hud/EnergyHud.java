/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.gui.hud;

import com.kuilunfuzhe.monvhua.features.floating.floating;
import com.kuilunfuzhe.monvhua.network.floating.FloatingEnergySyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;

public class EnergyHud {

    private static double currentEnergy = 100;
    private static double maxEnergy = 100;

    public static void register() {
        // 接收服务端同步的漂浮能量数据（同时接收 Floating 标签）
        ClientPlayNetworking.registerGlobalReceiver(FloatingEnergySyncS2CPacket.ID, (packet, context) -> {
            context.client().execute(() -> {
                currentEnergy = packet.currentEnergy();
                maxEnergy = packet.maxEnergy();
                // 同步 Floating 标签到 floating 类
                floating.syncFloatingTag(packet.hasFloatingTag());
                floating.syncFloatingActive(packet.floatingActive());
//                System.out.println("§e[调试] 收到能量+标签同步 - 能量: " + currentEnergy + ", Floating: " + packet.hasFloatingTag());
            });
        });

        // HUD 渲染
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;

            // 显示条件：漂浮中 或者 能量未满
            boolean shouldShow = floating.isFloating() || currentEnergy < maxEnergy;
            if (!shouldShow) return;

            int screenWidth = drawContext.guiWidth();
            int screenHeight = drawContext.guiHeight();
            int barWidth = 80;
            int barHeight = 5;
            int x = (screenWidth - barWidth) / 2;
            int y = screenHeight - 49;

            // 背景
            drawContext.fill(x, y, x + barWidth, y + barHeight, 0xFF444444);

            // 颜色根据能量百分比变化
            double percent = maxEnergy <= 0 ? 0 : currentEnergy / maxEnergy;
            int color;
            if (percent > 0.6) {
                color = 0xFF55AAFF; // 蓝色
            } else if (percent > 0.3) {
                color = 0xFFFFFF00; // 黄色
            } else {
                color = 0xFFFF5555; // 红色
            }

            int fillWidth = (int) (barWidth * Math.clamp(percent, 0.0, 1.0));
            if (percent > 0 && fillWidth == 0) fillWidth = 1;
            if (fillWidth > 0) {
                drawContext.fill(x, y, x + fillWidth, y + barHeight, color);
            }

            // 能量数值文字
            String text = String.format("%.0f/%.0f", currentEnergy, maxEnergy);
            int textX = x + barWidth + 5;
            int textY = y - 2;
            drawContext.drawString(client.font, text, textX, textY, 0xFFFFFF, true);
        });
    }
}
*/
