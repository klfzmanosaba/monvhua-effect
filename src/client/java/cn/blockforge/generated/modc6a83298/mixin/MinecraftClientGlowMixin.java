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

import cn.blockforge.generated.modc6a83298.client.PerceptionClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 能力二"魔女之息"的可见性开关——"查询原版发光的代码原理"的落点。
 *
 * 原版发光轮廓的完整链路（1.21.8）：
 *   LivingEntity#isGlowing()（服务端看"发光"效果）→ DataTracker 第 6 位同步到所有客户端
 *   → WorldRenderer.renderEntities 调 MinecraftClient#hasOutline(entity) 判定
 *   → 为真的实体改用 OutlineVertexConsumerProvider 渲染：轮廓写进专门的轮廓 framebuffer
 *     （那张画布上没有地形的深度），最后整层无深度 blit 到屏幕 → 穿墙可见。
 *
 * 我们不动效果本身（既视感只负责"被注视"提示与图标），只在这个最终判定处补一条规则：
 * 带 Perception 标签的玩家的客户端，把服务端"魔女之息"目标清单（与紫色方块同一条
 * 已验证送达的通道）里的实体当作发光来画。
 * 于是"和原版发光一样，但仅 Perception 玩家看得见"。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientGlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void hiromagic$dejaVuVisibleToPerception(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && PerceptionClientState.canSeeDejaVuGlow(entity)) {
            cir.setReturnValue(true);
        }
    }
}
