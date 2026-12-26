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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 禁行方块·防物理塞入（下落方块）：沙子/铁砧这类自由落体方块想从禁区上方掉进来时——
 * · tick 开头发现实体已经悬在禁区格子里：就地转化为掉落物并消失，方块永远不会落地成格；
 * · 兜底：同一个 tick 内"越过边界直接落地"的极限情况（速度上限 3.92 格/刻，正常撞不上），
 *   在 tick 结束时检查——若本刻刚落地的这一格在禁区内，把方块改回空气并原地吐出掉落物。
 * 对所有玩家一视同仁：物理机制，与标签无关。只在服务端执行，客户端跟着同步包走。
 */
@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityZoneMixin extends Entity {

    @Shadow public abstract BlockState getBlockState();

    public FallingBlockEntityZoneMixin(EntityType<?> type, Level world) {
        super(type, world);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void hiromagic$blockEntry(CallbackInfo ci) {
        if (this.level().isClientSide) return;
        if (!NoEntrySystem.protects(this.level(), this.blockPosition())) return;
        this.hiromagic$ejectBlock();
        this.discard();
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void hiromagic$undoLanding(CallbackInfo ci) {
        if (this.level().isClientSide || !this.isRemoved()) return;
        BlockPos landed = this.blockPosition();
        Level world = this.level();
        if (!NoEntrySystem.protects(world, landed)) return;
        BlockState carried = this.getBlockState();
        // 只有"本刻刚落地的就是这一格"才回滚，别误伤禁区内原有的方块。
        if (!world.getBlockState(landed).is(carried.getBlock())) return;
        world.setBlockAndUpdate(landed, Blocks.AIR.defaultBlockState());
        this.hiromagic$ejectBlock();
    }

    /** 把携带的方块吐成掉落物（拿得回来，不算吞方块）。 */
    private void hiromagic$ejectBlock() {
        BlockState state = this.getBlockState();
        Item item = state.getBlock().asItem();
        if (item != Items.AIR) {
            Block.popResource(this.level(), this.blockPosition(), new ItemStack(item));
        }
    }
}
