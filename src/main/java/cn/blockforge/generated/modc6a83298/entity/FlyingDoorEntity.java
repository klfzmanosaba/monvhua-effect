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

package cn.blockforge.generated.modc6a83298.entity;

import cn.blockforge.generated.modc6a83298.GeneratedMod;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 能力二·破门而入！被打飞出去的门/活板门。
 * 真正的弹射物（像射出的箭）：撞生物掉血，落地钉在地上，走近可拾取，
 * 60 秒没人捡就消失（类似箭矢）；外观按携带的方块渲染成整块门板。
 */
public class FlyingDoorEntity extends FlyingStackEntity {
    public FlyingDoorEntity(EntityType<? extends FlyingDoorEntity> type, Level world) {
        super(type, world);
    }

    public FlyingDoorEntity(Level world, double x, double y, double z, ItemStack stack, LivingEntity cause, double damageMult) {
        super(GeneratedMod.FLYING_DOOR, world, x, y, z, stack);
        // 门板本身有分量：额外 2 点基础伤害（按倍率放大）；门是实体方块 → 弹性物理（弹几下滚停）
        configureThrow(cause, damageMult, (float) (2.0 * damageMult), 1200, true);
    }
}
