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

import cn.blockforge.generated.modc6a83298.client.FloatQuakeState;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 漂浮·能力四/五的云层表演（客户端）。
 *
 * renderClouds 的第三个参数（本方法里唯一的"第一个 float"）就是本帧云层的绝对
 * 世界高度（WorldRenderer 从维度 cloud_height + 0.33 算好后传进来）。
 * 表演期间把这一个数换成 FloatQuakeState 本地缓动出来的高度——能力四开时云从
 * 192 格一路沉到施法者脚下（穿过地表往下掠，观感＝升空），关闭/切五时缓缓抬回
 * （观感＝下降）。
 * 没有表演时参数原样透传，并把本地基准对齐到维度默认值（末地压根不走这条路）。
 */
@Mixin(CloudRenderer.class)
public abstract class CloudRendererQuakeMixin {

    @ModifyVariable(
        method = "render(ILnet/minecraft/client/CloudStatus;FLnet/minecraft/world/phys/Vec3;F)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float hiromagic$performClouds(float cloudY) {
        return FloatQuakeState.cloudY(cloudY);
    }
}
