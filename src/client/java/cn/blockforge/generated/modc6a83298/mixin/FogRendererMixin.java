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

import cn.blockforge.generated.modc6a83298.client.BloodSkyState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 灭世魔女·血色天：把雾色染向血红。
 *
 * <p>1.21.8 的 public applyFog 会先调用 getFogColor 得到 Vector4f，然后把这个颜色
 * 写进 GPU 雾缓冲区，最后才把同一个 Vector4f 返回。旧版在 public applyFog 的 TAIL
 * 修改返回值时，缓冲区早已写好——实际只染了清屏背景色，地形雾仍是原色。
 *
 * <p>这里改为在私有 applyFog（真正写 UBO 的入口）的 HEAD 原地修改 fogColor 参数：
 * 同一个 Vector4f 对象既被写进雾缓冲区，也会作为 public applyFog 的返回值返回，
 * 于是地形雾和清屏背景色都会正确染色。水下/岩浆里仍不处理。
 */
@Mixin(FogRenderer.class)
public final class FogRendererMixin {

    @ModifyVariable(
        method = "updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V",
        at = @At("HEAD"), argsOnly = true)
    private Vector4f hiromagic$bloodFog(Vector4f fogColor) {
        try {
            if (fogColor == null) return null;
            float a = BloodSkyState.horizonTint();
            if (a <= 0.002f) return fogColor;
            Minecraft client = Minecraft.getInstance();
            Camera camera = client.gameRenderer == null ? null : client.gameRenderer.getMainCamera();
            if (camera != null && camera.getFluidInCamera() != FogType.NONE) return fogColor;
            fogColor.x += (BloodSkyState.BLOOD_R - fogColor.x) * a;
            fogColor.y += (BloodSkyState.BLOOD_G - fogColor.y) * a;
            fogColor.z += (BloodSkyState.BLOOD_B - fogColor.z) * a;
        } catch (Throwable ignored) {
            // 渲染修饰绝不能把整帧带走：失败时原样返回未染色的雾
        }
        return fogColor;
    }
}
