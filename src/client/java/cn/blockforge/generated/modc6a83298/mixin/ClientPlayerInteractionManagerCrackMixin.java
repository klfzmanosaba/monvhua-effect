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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 被动·快速破拆（客户端视角）：1.21.8 起，挖掘者自己屏幕上的裂纹每帧都被本地挖速重算覆盖。
 * 中了挖掘疲劳时本地挖速≈0，服务端计时器发的快速破拆档位会被立刻"按回"没裂纹的样子——
 * 看着就像被动没生效。这里在"正在快速破拆该方块"时跳过这次本地覆盖，
 * 让挖掘者和其他人一样只看服务端驱动的裂纹，进度真实、不受急迫/疲劳影响。
 *
 * <p>只静音裂纹还不够：本地 updateBlockBreakingProgress 仍会按本地工具速度累加
 * currentBreakingProgress，高效工具可能在服务端 1~5 tick 的计时器完成前就触发本地
 * breakBlock 预测。这里同时把该方块的本地挖掘增量钳成 0，本地不会再自行预测破坏，
 * 实际破坏完全交给服务端计时器与同步包。
 */
@Mixin(MultiPlayerGameMode.class)
public final class ClientPlayerInteractionManagerCrackMixin {

    @Redirect(method = "continueDestroyBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;destroyBlockProgress(ILnet/minecraft/core/BlockPos;I)V"))
    private void hiromagic$keepServerCracksDuringQuickMine(ClientLevel world, int entityId, BlockPos pos, int stage) {
        if (GeneratedModClient.isQuickMineOverlayTarget(pos)) return;
        world.destroyBlockProgress(entityId, pos, stage);
    }

    @Redirect(method = "continueDestroyBlock",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float hiromagic$freezeLocalMiningProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        if (GeneratedModClient.isQuickMineOverlayTarget(pos)) return 0.0F;
        return state.getDestroyProgress(player, world, pos);
    }
}
