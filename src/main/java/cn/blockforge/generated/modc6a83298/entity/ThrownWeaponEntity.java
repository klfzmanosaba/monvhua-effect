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
 * 能力三·投掷：被蓄力丢出去的手上物品。
 * 与飞门同一个弹射物基类：飞行段是正经弹道（不是掉落物）。
 * 伤害限制：只有"实体方块"（有碰撞体积的方块）和"带攻击力的工具"（剑、斧…）
 * 才砸得疼；牛肉、铁锭、枯叶堆这种零碎丢出去不痛不痒、直接穿过生物。
 * 撞到实体后卸力，实体方块弹/滚到停、工具钉住，走近可捡（耐久、附魔一点不丢），
 * 投出去的武器比门金贵，钉 2 分钟才消失。
 */
public class ThrownWeaponEntity extends FlyingStackEntity {
    public ThrownWeaponEntity(EntityType<? extends ThrownWeaponEntity> type, Level world) {
        super(type, world);
    }

    public ThrownWeaponEntity(Level world, double x, double y, double z, ItemStack stack) {
        super(GeneratedMod.THROWN_WEAPON, world, x, y, z, stack);
    }

    public void setThrowInfo(LivingEntity cause, double damageMult, float itemBaseDamage, boolean damageCapable) {
        configureThrow(cause, damageMult, itemBaseDamage, 2400, damageCapable);
    }

    /**
     * 投掷物从玩家眼前 0.7 格出生，本来就在空气里：不需要破门那种"飞出门口"豁免期。
     * 之前共用 4 tick 豁免 + 满蓄力约 3 格/tick，头几 tick 完全不做方块判定，
     * 一堵墙整个都在豁免距离里——这就是"投掷物穿墙"的根子。现在从第一 tick 起就撞。
     */
    @Override
    protected int startupTicks() {
        return 0;
    }
}
