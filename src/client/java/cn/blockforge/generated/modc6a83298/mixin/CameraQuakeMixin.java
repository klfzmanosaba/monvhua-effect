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
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 漂浮·能力四/五的"地震"镜头（客户端）。
 *
 * <p>旧版分别在 Camera.setPos(Vec3d) 和 setRotation(FF) 上注入，但 Camera.update
 * 一帧里会调用 setters 多次（第三人称的 inverseView、睡觉分支、moveBy 再调用一次
 * setPos），导致镜头抖动被叠加两次，inverseView 下 yaw/pitch 甚至会互相抵消。
 *
 * <p>现在改为在 Camera.update 的 TAIL 统一应用一次抖动：先算出完整的目标机位，
 * 再叠加一层位移与旋转，保证每帧、每种视角都只震一次。强度为 0 时原样返回。
 */
@Mixin(Camera.class)
public abstract class CameraQuakeMixin {

    @Shadow public abstract Vec3 getPosition();

    @Shadow public abstract float getYRot();

    @Shadow public abstract float getXRot();

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(
        method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
        at = @At("TAIL"))
    private void hiromagic$applyQuakeOnce(BlockGetter area, Entity focusedEntity, boolean thirdPerson,
                                         boolean inverseView, float tickProgress, CallbackInfo ci) {
        if (!FloatQuakeState.isShaking()) return;
        this.setRotation(
            this.getYRot() + FloatQuakeState.shakeYaw(),
            this.getXRot() + FloatQuakeState.shakePitch());
        this.setPosition(this.getPosition().add(
            FloatQuakeState.shakeOffsetX(),
            FloatQuakeState.shakeOffsetY(),
            FloatQuakeState.shakeOffsetZ()));
    }
}
