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

import cn.blockforge.generated.modc6a83298.client.LiquidClientState;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 液体操控·避水术：客户端水面行走（本地玩家的移动由客户端预测，物理也在客户端收尾，
 * 所以在这里把脚底"拍"到水面上最稳）。
 *
 * 配套：LiquidWalkFluidMixin 把水面声明成"可站立流体"，让原版 travel() 走陆地物理
 * （不是游泳那套 0.8 水阻 + 速度×0.02）；这里只负责"地板本身"——
 * ClientPlayerEntity.tickMovement() 的 TAIL（本地移动结算完、发包之前）找脚附近的水面：
 * · 脚低于水面 → 托回水面、抹掉下落速度（只往上托，绝不把站在岸上的人拽下来——
 *   旧版"脚已高于水面但速度为负"时照样 setPosition 到水面，这就是踏不出水面的根因）；
 * · 托住时顺手 setOnGround(true)：1.21.8 的 Entity.move 里"自动登台阶"分支要求
 *   isOnGround 才走 getStepHeight 那条路，登岸/踏进水面全靠这个标记；
 *   jump 键的处理（aiStep 里 isOnGround → jump()）也靠它，能正常跳。
 * 下蹲时完全不接管，想潜水就蹲着下去。服务端不动玩家坐标（原版没有水面固体的概念），
 * 以客户端预测为准；被别的液体/方块挤开时，下一 tick 的 TAIL 又会拍回来。
 */
@Mixin(net.minecraft.client.player.LocalPlayer.class)
public abstract class LiquidWaterWalkMixin {

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void hiromagic$walkOnWaterSurface(CallbackInfo ci) {
        if (!LiquidClientState.canWalkOnWater()) return;
        net.minecraft.client.player.LocalPlayer self =
            net.minecraft.client.player.LocalPlayer.class.cast(this);
        // 骑乘/旁观/死亡时不接管玩家本身的位置：否则会与载具位置互相打架
        if (self.isPassenger() || self.isSpectator() || !self.isAlive()) return;
        if (self.isShiftKeyDown()) return; // 下蹲 = 允许入水

        AABB box = self.getBoundingBox();
        // 水面扫描窗：脚底下一格多到头顶一点——既能兜住下落，也能接住"抬脚迈上高一格水面"
        BlockPos min = BlockPos.containing(box.minX, box.minY - 0.75, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.minY + 0.95, box.maxZ);
        double surface = Double.NEGATIVE_INFINITY;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!self.level().getFluidState(pos).is(FluidTags.WATER)) continue;
            double top = pos.getY() + 0.9; // 水面略低于整格顶，视觉上是"踩在水皮上"
            // 单次只托起一格多：潜到深水里松开下蹲时逐 tick 上浮，
            // 不会一格 tick 从湖底瞬移到湖面（服务端会当成异常拉扯）
            if (top > surface && top <= box.minY + 1.2) surface = top;
        }
        if (Double.isInfinite(surface)) return;
        if (box.minY > surface + 0.05) return; // 脚已站得比水面高（岸上）：完全不掺和

        if (box.minY < surface - 0.02) {
            self.setPos(self.getX(), surface, self.getZ());
            Vec3 vel = self.getDeltaMovement();
            if (vel.y < 0.0) {
                self.setDeltaMovement(new Vec3(vel.x, 0.0, vel.z));
                self.hurtMarked = true;
            }
        }
        self.setOnGround(true);
        self.fallDistance = 0.0f;
    }
}
