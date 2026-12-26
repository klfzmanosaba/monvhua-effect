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

import cn.blockforge.generated.modc6a83298.PowerSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 被动·快速破拆：原版 1.21.8 的挖掘裂纹是服务端按玩家实时挖速（急迫/挖掘疲劳都算在内）
 * 广播的。名单外方块交给怪力计时器接管后，这条原版通道必须闭嘴，否则疲劳下它一直发 0 档、
 * 急迫下它抢先发满档，把计时器的固定节奏搅乱（玩家看到的裂纹忽快忽慢，像没生效）。
 * 这里只在"该方块正被快速破拆计时占用"时静音发包，原版挖掘逻辑本身照常跑
 * （破坏落地前另由 PlayerBlockBreakEvents 拦掉）。
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerInteractionManagerCrackMixin {

    @Shadow @Final
    protected ServerPlayer player;

    /** 原版在"开始挖掘"时按当前挖速广播的第一档裂纹。 */
    @Redirect(method = "handleBlockBreakAction",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;destroyBlockProgress(ILnet/minecraft/core/BlockPos;I)V",
            ordinal = 0))
    private void hiromagic$muteCrackOnStart(ServerLevel world, int entityId, BlockPos pos, int stage) {
        if (PowerSystem.ownsQuickMineCracks(this.player, pos)) return;
        world.destroyBlockProgress(entityId, pos, stage);
    }

    /**
     * 原版在 STOP_DESTROY_BLOCK 成功破坏分支里清除裂纹的广播（ordinal=1）。
     * ABORT 分支的两个清除点（ordinal=2/3）不在这里静音：暂停宽限期内原版清掉后，
     * PowerSystem 恢复同一个目标时会强制重发一档裂纹（lastStage=-2），停顿手感由它兜底。
     */
    @Redirect(method = "handleBlockBreakAction",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;destroyBlockProgress(ILnet/minecraft/core/BlockPos;I)V",
            ordinal = 1))
    private void hiromagic$muteCrackOnStop(ServerLevel world, int entityId, BlockPos pos, int stage) {
        if (PowerSystem.ownsQuickMineCracks(this.player, pos)) return;
        world.destroyBlockProgress(entityId, pos, stage);
    }

    /** 原版每 tick 按挖速推进的裂纹广播：疲劳下几乎停在 0，急迫下飞快，都会盖掉计时器档位。 */
    @Redirect(method = "incrementDestroyProgress",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;destroyBlockProgress(ILnet/minecraft/core/BlockPos;I)V"))
    private void hiromagic$muteCrackOnProgress(ServerLevel world, int entityId, BlockPos pos, int stage) {
        if (PowerSystem.ownsQuickMineCracks(this.player, pos)) return;
        world.destroyBlockProgress(entityId, pos, stage);
    }
}
