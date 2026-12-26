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

import cn.blockforge.generated.modc6a83298.client.BloodSkyDome;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 灭世魔女·血色天：在原版天空底色（renderTopSky）提交之后、日月星辰之前，
 * 把"血色自信标插入点向外扩散"的天穹画进同一个天空 pass 里。
 * 具体几何与动画见 BloodSkyDome / BloodSkyState；血色为 0 时直接跳过，零开销。
 */
@Mixin(SkyRenderer.class)
public final class SkyRenderingMixin {

    @Inject(method = "renderSkyDisc", at = @At("TAIL"))
    private void hiromagic$bloodSkyDome(float red, float green, float blue, CallbackInfo ci) {
        // 主菜单全景也会渲染天空并走到这里：血色天没开启时本来就是零开销直返，
        // 万一内部出问题也吞掉，绝不把游戏渲染整体带崩。
        try {
            BloodSkyDome.render();
        } catch (Throwable ignored) {
        }
    }
}
