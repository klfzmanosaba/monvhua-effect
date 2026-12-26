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

import cn.blockforge.generated.modc6a83298.GeneratedMod;
import cn.blockforge.generated.modc6a83298.entity.LiquidOrbEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 水球 / 血球的渲染：一张朝向相机的贴图四边形（billboard），
 * 贴图就是画好的那颗球（textures/entity/water_ball.png / blood_ball.png）。
 * 用 emissive 图层：球体自带"亮起来"的观感，不受环境光压暗。
 */
public final class LiquidOrbRenderer extends EntityRenderer<LiquidOrbEntity, LiquidOrbRenderer.OrbState> {
    private static final ResourceLocation WATER_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/entity/water_ball.png");
    private static final ResourceLocation BLOOD_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/entity/blood_ball.png");
    /** 球体视觉直径（格）：比判定箱略大一点，看着"有料"。 */
    private static final float SIZE = 0.5f;

    public LiquidOrbRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    /** 带 kind 标记的渲染状态（updateRenderState 从实体数据流抄一次）。 */
    public static final class OrbState extends EntityRenderState {
        public boolean blood;
    }

    @Override
    public OrbState createRenderState() {
        return new OrbState();
    }

    @Override
    public void extractRenderState(LiquidOrbEntity entity, OrbState state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        state.blood = entity.isBlood();
    }

    /** 判定箱很小，别按原版包围盒把近镜头的球裁掉。 */
    @Override
    public boolean shouldRender(LiquidOrbEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(OrbState state, PoseStack matrices, MultiBufferSource providers, int light) {
        ResourceLocation texture = state.blood ? BLOOD_TEXTURE : WATER_TEXTURE;
        float half = SIZE / 2.0f;
        matrices.pushPose();
        // 公告板方向：与原版火焰同款，直接乘相机旋转（取共轭会转反）
        Quaternionf camRot = Minecraft.getInstance().getEntityRenderDispatcher().camera.rotation();
        matrices.mulPose(camRot);
        Matrix4f matrix = matrices.last().pose();
        VertexConsumer consumer = providers.getBuffer(RenderType.entityTranslucentEmissive(texture));
        // 整张贴图铺到四边形上（左上、左下、右下、右上）
        quad(consumer, matrix, -half, half, 0.0f, 0.0f);
        quad(consumer, matrix, -half, -half, 0.0f, 1.0f);
        quad(consumer, matrix, half, -half, 1.0f, 1.0f);
        quad(consumer, matrix, half, half, 1.0f, 0.0f);
        matrices.popPose();
        super.render(state, matrices, providers, light);
    }

    private static void quad(VertexConsumer c, Matrix4f m, float x, float y, float u, float v) {
        // overlay 必须用 DEFAULT_UV：0x00000000 采到叠加图集左上角的"受伤红"格，
        // 白贴图会被整个蒙上一层红（第 76 轮眼球"视线"同款坑）。
        c.addVertex(m, x, y, 0.0f).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(0xF000F0).setNormal(0.0f, 0.0f, 1.0f);
    }
}
