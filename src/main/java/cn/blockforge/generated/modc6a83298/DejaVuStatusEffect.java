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

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * "既视感"（Déjà vu）——魔女之息（感知能力二）挂在被注视目标身上的状态效果。
 *
 * 它本身不加任何属性，只做两件事：
 * 1. 让被挂上的玩家收到"你感到什么东西正在注视着你"的动作栏提示（服务端施加时发）；
 * 2. 作为"被感知"的标记同步给所有客户端——带 Perception 标签的玩家客户端
 *    （MinecraftClientGlowMixin）会把带这个效果的实体按原版"发光"的轮廓管线渲染，
 *    无视墙体；没标签的玩家什么都看不到，被挂的人自己也看不到轮廓。
 *
 * 之所以不直接用原版发光效果：原版发光的轮廓对**所有**玩家可见，不符合"仅持有者可见"。
 */
public final class DejaVuStatusEffect extends MobEffect {
    public DejaVuStatusEffect() {
        // NEUTRAL（中性）+ 幽紫色；轮廓可见性由混入按 Perception 标签把关，效果本身无属性
        super(MobEffectCategory.NEUTRAL, 0x9B59D0);
    }
}
