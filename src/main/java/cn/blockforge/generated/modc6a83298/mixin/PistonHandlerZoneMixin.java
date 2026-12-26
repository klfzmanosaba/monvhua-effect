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
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;

/**
 * 禁行方块·防物理塞入（活塞）：原版推 block 前由 {@code PistonHandler.calculatePush()}
 * 先算好"哪些方块会移动、哪些会被压碎"，但真正把世界改掉的就是这次返回值 true。
 * 我们在 RETURN 处复查这份计划，任何一条踩到禁区就把结果改成 false——活塞整个动作作废，
 * 一格都不会动，从源头禁止把方块推进/拉进禁行方块构成的竖直禁区（上方 70 格的柱体、
 * 下方直达世界底部；也不允许压碎禁区内的方块、
 * 不允许活塞头伸进禁区占格）。对所有玩家一视同仁：这是"外部物理机制"，与标签无关。
 */
@Mixin(PistonStructureResolver.class)
public abstract class PistonHandlerZoneMixin {

    @Shadow @Final private Level level;
    @Shadow @Final private BlockPos pistonPos;
    @Shadow @Final private boolean extending;

    @Shadow public abstract Direction getPushDirection();

    @Shadow public abstract List<BlockPos> getToPush();

    @Shadow public abstract List<BlockPos> getToDestroy();

    @Inject(method = "resolve", at = @At("RETURN"), cancellable = true)
    private void hiromagic$freezeZones(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        Direction move = this.getPushDirection();
        // 被推的方块：出发格或目标格踩进禁区都不行（推进来、拉出去、在禁区里挪位都算改动）。
        for (BlockPos moved : this.getToPush()) {
            if (NoEntrySystem.protects(this.level, moved)
                || NoEntrySystem.protects(this.level, moved.relative(move))) {
                cir.setReturnValue(false);
                return;
            }
        }
        // 活塞伸出时会被直接压碎的方块（花草之类）：禁区内的一律不许碎。
        for (BlockPos broken : this.getToDestroy()) {
            if (NoEntrySystem.protects(this.level, broken)) {
                cir.setReturnValue(false);
                return;
            }
        }
        // 伸出时活塞头要占据的那一格也算"往禁区里放方块"。
        if (!this.extending && NoEntrySystem.protects(this.level, this.pistonPos.relative(move))) {
            cir.setReturnValue(false);
        }
    }
}
