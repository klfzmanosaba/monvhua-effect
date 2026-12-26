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

import cn.blockforge.generated.modc6a83298.entity.OverloadAfterimageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 复用原版玩家模型和皮肤，只把残影模型染成服务端同步的单色。 */
public final class OverloadAfterimageRenderer extends EntityRenderer<OverloadAfterimageEntity, PlayerRenderState> {
    private static final Logger LOGGER = LoggerFactory.getLogger("hiromagic-client");

    /** 借用的玩家渲染器；万一创建失败就是 null（此时残影不显示，但游戏照常跑）。 */
    private final TintedPlayerRenderer playerRenderer;
    /** 兜底开关：残影自己出错时只关掉残影，绝不把整个游戏带崩。 */
    private boolean disabled;

    public OverloadAfterimageRenderer(EntityRendererProvider.Context context) {
        // 坑提醒：super(context) 内部就会回调一次 createRenderState()，
        // 那会儿下面这个字段还没赋值呢。所以 createRenderState() 绝对不许碰任何实例字段
        // （r46~r48 的"黑屏但能听见音乐、随后闪退"就是这个空指针引起的资源包加载失败）。
        super(context);
        this.shadowRadius = 0.0f;
        this.shadowStrength = 0.0f;
        TintedPlayerRenderer renderer;
        try {
            renderer = new TintedPlayerRenderer(context);
        } catch (Throwable t) {
            LOGGER.error("hiromagic: 残影用的玩家渲染器创建失败，本次游戏不再显示过载残影。", t);
            renderer = null;
        }
        this.playerRenderer = renderer;
    }

    @Override
    public PlayerRenderState createRenderState() {
        // 只做一件事：new 一个状态对象。原版 PlayerEntityRenderer.createRenderState() 也是这么干的。
        return new PlayerRenderState();
    }

    @Override
    public void extractRenderState(OverloadAfterimageEntity entity, PlayerRenderState state, float tickDelta) {
        state.isInvisible = true;
        if (playerRenderer == null || disabled) return;
        try {
            super.extractRenderState(entity, state, tickDelta);
            Entity owner = entity.level().getEntity(entity.getOwnerId());
            if (!(owner instanceof AbstractClientPlayer player)) return;
            playerRenderer.tint = entity.getColor();
            playerRenderer.extractRenderState(player, state, tickDelta);
            state.x = Mth.lerp(tickDelta, entity.xOld, entity.getX());
            state.y = Mth.lerp(tickDelta, entity.yOld, entity.getY());
            state.z = Mth.lerp(tickDelta, entity.zOld, entity.getZ());
            state.passengerOffset = Vec3.ZERO;
            state.appearsGlowing = false;
            state.isInvisible = false;
        } catch (Throwable t) {
            disable("状态同步", t);
            state.isInvisible = true;
        }
    }

    @Override
    public void render(PlayerRenderState state, PoseStack matrices, MultiBufferSource providers, int light) {
        if (playerRenderer == null || disabled || state.isInvisible) return;
        try {
            playerRenderer.render(state, matrices, providers, light);
        } catch (Throwable t) {
            disable("画面绘制", t);
        }
    }

    private void disable(String what, Throwable t) {
        if (disabled) return;
        disabled = true;
        LOGGER.error("hiromagic 过载残影" + what + "异常，已停用残影显示（游戏继续运行）。", t);
    }

    private static final class TintedPlayerRenderer extends PlayerRenderer {
        private int tint = 0xFFFF2020;

        TintedPlayerRenderer(EntityRendererProvider.Context context) {
            super(context, false);
        }

        @Override
    protected int getModelTint(PlayerRenderState state) {
            return tint;
        }
    }
}
