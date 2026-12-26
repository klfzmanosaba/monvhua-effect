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
import cn.blockforge.generated.modc6a83298.entity.BlackHoleOrbEntity;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 茈（管理员魔法一）：黑洞球渲染器。
 *
 * 外观：本渲染器只负责蓄力期的蓝/红小球与融合闪光；黑洞本体、紫色吸积盘和
 * 真实背景引力透镜由 {@link ChiLensPostRenderer} 在整帧世界渲染后统一绘制。
 *
 * 尺寸：黑洞沿用旧紫球的出现时机，并在融合结束后随蓄力继续变大，蓄满时正好
 * 半径 1 格；发射后沿用服务端半径同步（前 5 格行程涨到 3 格），渲染器只按数
 * 绘制黑洞。只放大视觉尺寸，不改动伤害、碰撞和沿途清块逻辑。
 *
 * 蓄力期动画：
 * · 球不再"钉"在实体坐标上（实体蓄力段根本不动，服务端零发包）——渲染器每帧
 *   按"主人的插值眼位 + 插值朝向"现算锚点，球是焊在准星上的，60+ FPS 下零抖动；
 * · 动画三幕：0~45% 一深蓝一鲜红两颗直径 1 格的小球绕轴对旋、逐渐靠近；
 *   45%~55% 两球撞进中心融合，黑洞在原紫球出现时刻显现并伴一圈白色闪光；
 *   55%~100% 黑洞随蓄力继续变大，蓄满到半径 1 格（发射后的 1→3 膨胀保持原逻辑）。
 */
public class BlackHoleOrbRenderer extends EntityRenderer<BlackHoleOrbEntity, BlackHoleOrbRenderer.OrbRenderState> {
    public static final ResourceLocation GLOW_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "textures/entity/orb_glow.png");

    /** 全亮照明（emissive 层其实不用它算光，但顶点格式要求提供）。 */
    private static final int FULL_BRIGHT = 0xF000F0;
    /** 红蓝小球的固定光源方向，顶点明暗让它看起来是实心球。 */
    private static final float LIGHT_X = 0.35f;
    private static final float LIGHT_Y = 0.80f;
    private static final float LIGHT_Z = 0.49f;

    /** 蓄力左球：深海军蓝（不是浅天蓝），高亮面 20/60/195，暗面由明暗系数压到近黑蓝。 */
    private static final int BLUE_R = 20, BLUE_G = 60, BLUE_B = 195;
    /** 蓄力右球：鲜红（不是肉粉/橙红），高亮面 248/22/34。 */
    private static final int RED_R = 248, RED_G = 22, RED_B = 34;
    /** 深/浓色在暗背景下容易被"吃掉"，光晕浓度比浅色时略高一点。 */
    private static final float MINI_GLOW_ALPHA = 0.42f;
    /** 经纬网格密度：16×32 面片，球半径再大也顺滑，顶点量又很小。 */
    private static final int STACKS = 16;
    private static final int SECTORS = 32;

    public BlackHoleOrbRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    /** 渲染状态：从实体同步来的半径/进度，外加本帧现算的准星锚点偏移。 */
    public static class OrbRenderState extends EntityRenderState {
        public boolean charging = true;
        public float progress = 0.0f;
        /** 蓄力期：锚点相对实体渲染坐标的偏移（每帧由主人眼位+视线现算）。 */
        public double anchorOffsetX;
        public double anchorOffsetY;
        public double anchorOffsetZ;
        public boolean hasAnchor;
    }

    @Override
    public OrbRenderState createRenderState() {
        return new OrbRenderState();
    }

    @Override
    public void extractRenderState(BlackHoleOrbEntity entity, OrbRenderState state, float tickDelta) {
        super.extractRenderState(entity, state, tickDelta);
        state.charging = entity.isCharging();
        state.progress = Mth.clamp(entity.getChargeProgress(), 0.0f, 1.0f);
        state.hasAnchor = false;
        if (!state.charging) return;
        // —— 蓄力期锚点：主人插值眼位 + 插值视线 × (1.7 + 当前动画半径) ——
        Entity owner = entity.level().getEntity(entity.getOwnerEntityId());
        if (owner == null) return;
        float visualRadius = (float) chargeVisualRadius(state.progress);
        Vec3 eye = owner.getPosition(tickDelta)
            .add(0.0, owner.getEyeHeight(), 0.0);
        Vec3 look = owner.calculateViewVector(owner.getXRot(tickDelta), owner.getYRot(tickDelta));
        Vec3 anchor = eye.add(look.scale(1.7 + visualRadius));
        // 实体渲染坐标（插值后）到锚点的偏移；矩阵已平移至实体插值位置，直接 translate 即可
        double entityX = Mth.lerp(tickDelta, entity.xOld, entity.getX());
        double entityY = Mth.lerp(tickDelta, entity.yOld, entity.getY());
        double entityZ = Mth.lerp(tickDelta, entity.zOld, entity.getZ());
        state.anchorOffsetX = anchor.x - entityX;
        state.anchorOffsetY = anchor.y - entityY;
        state.anchorOffsetZ = anchor.z - entityZ;
        state.hasAnchor = true;
    }

    /** 蓄力动画的视觉半径曲线（与 AdminMagicSystem.chargeRadius 一致）：融合后保持 1 格。 */
    static double chargeVisualRadius(float ratio) {
        if (ratio < 0.45) return 0.5;
        if (ratio < 0.55) return 0.5 + 0.5 * (ratio - 0.45) / 0.10;
        return 1.0;
    }

    /** 球体大小和碰撞箱不成比例，别按原版包围盒裁掉。 */
    @Override
    public boolean shouldRender(BlackHoleOrbEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(OrbRenderState state, PoseStack matrices, MultiBufferSource providers, int light) {
        if (state.charging) {
            matrices.pushPose();
            renderCharge(state, matrices, providers);
            matrices.popPose();
        }
        super.render(state, matrices, providers, light);
    }

    // ---------------------------------------------------------------- 蓄力动画

    private void renderCharge(OrbRenderState state, PoseStack matrices, MultiBufferSource providers) {
        float p = state.progress;
        if (state.hasAnchor) {
            matrices.translate(state.anchorOffsetX, state.anchorOffsetY, state.anchorOffsetZ);
        }
        float seconds = (System.currentTimeMillis() % 100_000L) / 1000f;
        Quaternionf camRot = Minecraft.getInstance().getEntityRenderDispatcher().camera.rotation();
        // 公告板方向：原版（renderFire 等）直接乘 camera.getRotation()，取共轭会转反
        Quaternionf billboard = new Quaternionf(camRot);

        // —— 第一幕：蓝/红两个直径 1 格的真实球面对旋靠近并融合 ——
        float dualFade = p < 0.46f ? 1.0f : Math.max(0.0f, 1.0f - (p - 0.46f) / 0.10f);
        if (dualFade > 0.01f) {
            float t = Math.min(1.0f, p / 0.55f);
            // 两球间距：从 0.85 收拢到 0.04；半径 0.5，后段会真实穿合在一起
            float separation = 0.85f - 0.81f * (t * t * (3.0f - 2.0f * t));
            float merge = p <= 0.44f ? 0.0f : Mth.clamp((p - 0.44f) / 0.12f, 0.0f, 1.0f);
            float miniRadius = 0.5f * (1.0f - merge * 0.82f);
            float spin = seconds * 2.2f;
            Vector3f axis = new Vector3f(
                Mth.cos(spin), Mth.sin(spin * 0.63f) * 0.45f, Mth.sin(spin)).normalize();
            Vector3f offset = new Vector3f(axis).mul(separation);
            int alpha = (int) (255 * dualFade);
            drawMiniOrb(matrices, providers, billboard, offset, miniRadius, alpha, BLUE_R, BLUE_G, BLUE_B);
            drawMiniOrb(matrices, providers, billboard, new Vector3f(offset).mul(-1.0f), miniRadius, alpha, RED_R, RED_G, RED_B);
        }

        // —— 融合闪光：45%~60% 一圈白亮冲击波扩散出去 ——
        if (p > 0.44f && p < 0.62f) {
            float k = (p - 0.44f) / 0.18f;
            float flashSize = 0.6f + 2.2f * k;
            int flashAlpha = (int) (220 * (1.0f - k));
            matrices.pushPose();
            matrices.mulPose(billboard);
            drawGlowQuad(providers.getBuffer(RenderType.entityTranslucentEmissive(GLOW_TEXTURE)),
                matrices.last().pose(), flashSize, 255, 245, 255, flashAlpha);
            matrices.popPose();
        }

    }

    /**
     * 蓄力小球：真正的三维经纬网格球，半径 0.5 就是直径 1 格；
     * 用固定方向明暗做出球面起伏，外面只加一层很淡的光晕，不再是红蓝贴纸。
     */
    private void drawMiniOrb(PoseStack matrices, MultiBufferSource providers, Quaternionf billboard,
                             Vector3f offset, float radius, int alpha, int r, int g, int b) {
        if (radius <= 0.02f || alpha <= 4) return;
        matrices.pushPose();
        matrices.translate(offset.x, offset.y, offset.z);
        drawSphere(providers.getBuffer(HiromagicRenderLayers.orb(GLOW_TEXTURE)),
            matrices.last().pose(), radius, r, g, b, alpha);
        // 同色柔光只做氛围，实体轮廓由上面的球面网格提供；光晕不写深度，避免挡成一块圆盘
        matrices.pushPose();
        matrices.mulPose(billboard);
        drawGlowQuad(providers.getBuffer(RenderType.entityTranslucentEmissive(GLOW_TEXTURE)),
            matrices.last().pose(), radius * 1.18f, r, g, b, (int) (alpha * MINI_GLOW_ALPHA));
        matrices.popPose();
        matrices.popPose();
    }

    /**
     * 蓄力期黑洞外观半径：沿用旧紫球的出现时机（44%~52% 由小到大显现），
     * 融合结束（55%）后随剩余蓄力继续变大，蓄满时正好 1 格，与发射半径无缝衔接。
     */
    static float chargeBlackHoleRadius(float p) {
        float appear = Mth.clamp((p - 0.44f) / 0.08f, 0.0f, 1.0f);
        float grow = Mth.clamp((p - 0.55f) / 0.45f, 0.0f, 1.0f);
        return (0.5f + 0.5f * grow) * appear;
    }

    // ---------------------------------------------------------------- 几何

    /** 蓄力小球使用的经纬网格球；顶点取光晕贴图中心白像素，由固定方向明暗塑形。 */
    private static void drawSphere(VertexConsumer consumer, Matrix4f matrix, float radius,
                                   int r, int g, int b, int a) {
        for (int i = 0; i < STACKS; i++) {
            float phi0 = (float) (Math.PI * i / STACKS);
            float phi1 = (float) (Math.PI * (i + 1) / STACKS);
            for (int j = 0; j < SECTORS; j++) {
                float th0 = (float) (Math.PI * 2.0 * j / SECTORS);
                float th1 = (float) (Math.PI * 2.0 * (j + 1) / SECTORS);
                sphereVertex(consumer, matrix, radius, phi0, th0, 0.5f, 0.5f, r, g, b, a);
                sphereVertex(consumer, matrix, radius, phi0, th1, 0.5f, 0.5f, r, g, b, a);
                sphereVertex(consumer, matrix, radius, phi1, th1, 0.5f, 0.5f, r, g, b, a);
                sphereVertex(consumer, matrix, radius, phi1, th0, 0.5f, 0.5f, r, g, b, a);
            }
        }
    }

    private static void sphereVertex(VertexConsumer c, Matrix4f m, float radius, float phi, float theta,
                                     float u, float v, int cr, int cg, int cb, int ca) {
        float sinPhi = (float) Math.sin(phi);
        float nx = sinPhi * (float) Math.cos(theta);
        float ny = (float) Math.cos(phi);
        float nz = sinPhi * (float) Math.sin(theta);
        float diffuse = Math.max(0.0f, nx * LIGHT_X + ny * LIGHT_Y + nz * LIGHT_Z);
        float factor = 0.45f + 0.60f * diffuse;
        cr = Math.min(255, Math.max(0, (int) (cr * factor)));
        cg = Math.min(255, Math.max(0, (int) (cg * factor)));
        cb = Math.min(255, Math.max(0, (int) (cb * factor)));
        c.addVertex(m, nx * radius, ny * radius, nz * radius)
            .setColor(cr, cg, cb, ca)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_BRIGHT)
            .setNormal(nx, ny, nz);
    }

    /** 朝向相机的发光面片：以原点为中心、边长 2*size 的正方形，整张径向渐变贴上去。 */
    private static void drawGlowQuad(VertexConsumer c, Matrix4f m, float size, int r, int g, int b, int a) {
        c.addVertex(m, -size, size, 0.0f).setColor(r, g, b, a).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, size, size, 0.0f).setColor(r, g, b, a).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, size, -size, 0.0f).setColor(r, g, b, a).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, -size, -size, 0.0f).setColor(r, g, b, a).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0.0f, 0.0f, 1.0f);
    }
}
