/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.event;

import com.kuilunfuzhe.monvhua.features.floating.floating;
import com.kuilunfuzhe.monvhua.network.floating.FloatingEnergySyncS2CPacket;
import com.kuilunfuzhe.monvhua.network.floating.FullWitchTagSyncS2CPacket;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

public class ServerTickHandler {

    private static int syncTick = 0;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // 能量消耗和回复
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                floating.tickEnergy(player);
            }

            // 每 5 tick 同步一次能量到客户端
            syncTick++;
            if (syncTick >= 5) {
                syncTick = 0;
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    double current = floating.getEnergy(player);
                    double max = floating.getMaxEnergy();
                    boolean hasFloatingTag = player.getTags().contains("Floating");
                    boolean floatingActive = floating.isFloatingServer(player.getUUID());

                    // 同步能量（现在包含标签）
                    ServerPlayNetworking.send(player, new FloatingEnergySyncS2CPacket(current, max, hasFloatingTag, floatingActive));

                    // 同步标签（原有逻辑保留）
                    ServerPlayNetworking.send(player, new FullWitchTagSyncS2CPacket(
                            player.getTags().contains("MonvhuaFull"),
                            floating.hasFullWitchFlight(player),
                            hasFloatingTag
                    ));
                }
            }
        });
    }
}
*/
