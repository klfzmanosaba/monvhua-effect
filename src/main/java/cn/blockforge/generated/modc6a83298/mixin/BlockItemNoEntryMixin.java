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

import cn.blockforge.generated.modc6a83298.NoEntrySystem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 禁行方块·防放置：拦在 {@code BlockItem.place(ItemPlacementContext, BlockState)} ——
 * 这是所有方块物品真正把方块写进世界的最后一站（床/门这类多格方块的第二格也走这里）。
 * 带 "player" 标签的玩家往禁区里放方块时直接返回 false，让"放置"在生效前就失败：
 * 物品不会被消耗、方块不会先出现再消失，从根上杜绝"先放后拆"式吞方块和掉落物刷屏。
 * 玩家为 null 的调用（发射器等）不在本条管制范围，物理侧由活塞/掉落两个 Mixin 兜底。
 * 客户端与服务端各自跑一遍，判定完全一致，连放置闪回都没有。
 */
@Mixin(net.minecraft.world.item.BlockItem.class)
public abstract class BlockItemNoEntryMixin {

    @Inject(method = "placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z",
        at = @At("HEAD"), cancellable = true)
    private static void hiromagic$denyPlaceInZone(BlockPlaceContext context, BlockState state,
                                                  CallbackInfoReturnable<Boolean> cir) {
        Player player = context.getPlayer();
        if (player == null) return;
        Level world = context.getLevel();
        BlockPos target = context.getClickedPos();
        if (NoEntrySystem.deniesPlace(world, player, target)) {
            cir.setReturnValue(false);
            return;
        }
        // 床/门这类多方块物品只在这里检查主格还不够：第二格由方块自己的 onPlaced 写入，
        // 不经过第二次 BlockItem.place。主格在区外、第二格探入禁区的斜放必须一起拒绝。
        BlockPos second = null;
        if (state.getBlock() instanceof BedBlock && state.hasProperty(BedBlock.FACING)) {
            second = target.relative(state.getValue(BedBlock.FACING));
        } else if (state.getBlock() instanceof DoorBlock && state.hasProperty(DoorBlock.HALF)) {
            second = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? target.above() : target.below();
        }
        if (second != null && NoEntrySystem.deniesPlace(world, player, second)) {
            cir.setReturnValue(false);
        }
    }
}
