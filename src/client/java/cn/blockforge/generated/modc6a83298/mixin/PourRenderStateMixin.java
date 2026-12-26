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

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import cn.blockforge.generated.modc6a83298.client.PourRenderStateAccess;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;

/** 给玩家渲染状态加两个浇灌动画字段（渲染状态会跨帧复用，每帧必须重写）。 */
@Mixin(PlayerRenderState.class)
public class PourRenderStateMixin implements PourRenderStateAccess {
    @Unique
    private int hiromagic$pourTickValue = -1;
    @Unique
    private boolean hiromagic$potionOnLeftValue = true;

    @Override
    @Unique
    public int hiromagic$pourTick() {
        return this.hiromagic$pourTickValue;
    }

    @Override
    @Unique
    public boolean hiromagic$potionOnLeft() {
        return this.hiromagic$potionOnLeftValue;
    }

    @Override
    @Unique
    public void hiromagic$setPour(int tick, boolean potionOnLeft) {
        this.hiromagic$pourTickValue = tick;
        this.hiromagic$potionOnLeftValue = potionOnLeft;
    }
}
