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

/*
 * hiromagic —— 本模组的创作者及拥有者仅属于：寒墨霜笙。
 * 保留所有权利（All Rights Reserved），未经许可不得分发、修改或商用。
 */
package cn.blockforge.generated.modc6a83298;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * "禁行方块"：放下来之后，它自己这一格 + 正上方 70 格 + 正下方直到世界底部（基岩层）
 * 的竖直范围构成一片"禁区"——上方是一根 70 格的柱子，下方把整列地基一路封穿。
 *
 * 禁区效果（判定与拦截全部在 {@link NoEntrySystem} 及三个 Mixin 里）：
 * · 带 "player" 命令标签的玩家进入禁区 → 自动挂上 Silenced 沉默标签；离开禁区 →
 *   只有"是我们挂上的"才回收，别人提前给的沉默不会被误删；
 * · 带 "player" 标签的玩家改不动禁区里的任何方块：破坏被服务端直接取消（不出掉落物）、
 *   放置被 Mixin 拦在生效之前（方块原样留在背包里，不吞不刷）；
 * · 活塞推入、方块垂直掉落也进不来（PistonHandlerZoneMixin / FallingBlockEntityZoneMixin）；
 * · 不带标签的玩家（管理端）完全不受影响，照常摆放、拆除。
 *
 * 本体是普通实心方块：硬度 8、抗爆 240（苦力怕/普通 TNT 炸不掉，防绕过后拆家），
 * 破坏掉落自己。
 */
public class NoEntryBlock extends Block {
    public static final MapCodec<NoEntryBlock> CODEC = simpleCodec(NoEntryBlock::new);

    public NoEntryBlock(BlockBehaviour.Properties settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }
}
