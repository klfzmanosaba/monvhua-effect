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

package cn.blockforge.generated.modc6a83298;

import net.minecraft.world.item.Item;

/**
 * "治愈"魔法物品。
 * 开/关与施放全部由客户端检测"释放魔法键"（默认鼠标侧键5，控制界面可改）的边沿
 * 发 ToggleAbilityPayload / UseStatePayload 完成，一次按下只翻一次开关；
 * 原版右键不再被本模组做任何判定，物品本身不需要处理任何交互。
 */
public final class HealingItem extends Item {
    public HealingItem(Properties settings) {
        super(settings);
    }
}
