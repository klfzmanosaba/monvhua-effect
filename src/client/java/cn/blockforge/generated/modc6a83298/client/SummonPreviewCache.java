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

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * 配置面板/选择界面里的生物"立绘"缓存。
 *
 * 用 EntityRenderDispatcher（走原版 InventoryScreen.drawEntity 那条 GUI 实体渲染通道，
 * 和背包里看自己、配方书看生物是同一套）把每种生物在界面里画出来：
 * 每种生物创建一个"只在界面里存在、从不进世界"的活体实例，缓存复用——
 * 它每帧 tick 一次，所以眨眼、摆翅、呼吸这些待机动画都是活的。
 * 视角固定正面（drawEntity 的鼠标参数喂界面框中心点，偏航角就锁死在 180°）。
 * 非活体类实体（展示框、船、投射物等画不了 3D）返回 null，界面退化成只显示名字。
 */
public final class SummonPreviewCache {
    /** 经验值：InventoryScreen 那套配方里 size=30 时一个 1.8 格高的玩家约占 78 像素。 */
    private static final float PX_PER_BLOCK_PER_SIZE = 1.44F;

    private static final Map<String, LivingEntity> CACHE = new HashMap<>();

    private SummonPreviewCache() {
    }

    /** 取（必要时创建）某实体类型的界面预览实例；画不了的类型返回 null。 */
    public static LivingEntity get(EntityType<?> type, String idText) {
        LivingEntity cached = CACHE.get(idText);
        if (cached != null) return cached;
        if (CACHE.containsKey(idText)) return null; // 已试过，创建失败/不是活体
        LivingEntity built = build(type, idText);
        CACHE.put(idText, built);
        return built;
    }

    private static LivingEntity build(EntityType<?> type, String idText) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return null;
        try {
            Entity raw = type.create(client.level, EntitySpawnReason.COMMAND);
            if (!(raw instanceof LivingEntity living)) return null;
            living.setNoGravity(true);
            living.setInvisible(false);
            living.setSilent(true);
            return living;
        } catch (Throwable t) {
            // 个别模组生物的构造器可能挑世界/挑参数，画不出来就退化成纯文字，绝不让界面崩
            return null;
        }
    }

    /**
     * 把生物画进 (x1,y1)-(x2,y2) 的框里，固定正面、按框高自适应缩放（留 targetHeight 像素的净高）。
     */
    public static void draw(GuiGraphics context, LivingEntity entity, int x1, int y1, int x2, int y2) {
        try {
            int boxW = x2 - x1;
            int boxH = y2 - y1;
            if (boxW <= 4 || boxH <= 4) return;
            entity.tick(); // 推进动画（age、肢体摆动），失败也不影响下一帧重试
            float height = Math.max(0.4F, entity.getBbHeight() * Math.max(0.25F, entity.getScale()));
            int size = Mth.clamp(Math.round(boxH * 0.92F / (PX_PER_BLOCK_PER_SIZE * height)), 2, 512);
            float cx = x1 + boxW / 2.0F;
            float cy = y1 + boxH / 2.0F;
            InventoryScreen.renderEntityInInventoryFollowsMouse(context, x1, y1, x2, y2, size, 0.0625F, cx, cy, entity);
        } catch (Throwable ignored) {
            // 渲染某帧异常直接跳过这一帧，界面其余部分照常
        }
    }

    public static void clear() {
        CACHE.clear();
    }
}
