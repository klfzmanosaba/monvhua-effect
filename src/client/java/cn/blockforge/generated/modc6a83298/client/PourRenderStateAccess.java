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

package cn.blockforge.generated.modc6a83298.client;

/**
 * 挂在 PlayerEntityRenderState 上的浇灌动画数据通道：
 * 渲染状态提取时（有实体引用）写入，模型摆臂时（只有状态）读取。
 */
public interface PourRenderStateAccess {
    /** 浇灌动画 tick；-1 表示该玩家没在浇灌。 */
    int hiromagic$pourTick();

    /** 药水瓶挂在哪条模型手臂上（true=左臂；主手惯用手为右时副手在左）。 */
    boolean hiromagic$potionOnLeft();

    void hiromagic$setPour(int tick, boolean potionOnLeft);
}
