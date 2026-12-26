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
package cn.blockforge.generated.modc6a83298.client;

import cn.blockforge.generated.modc6a83298.GazeBlock;
import cn.blockforge.generated.modc6a83298.GazeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * "视线"眼球渲染器：一格 1~3 只眼，每只眼在 1×1 方块内随机位置、随机大小、
 * 随机贴图组（推导见 {@link GazeLayout}）。
 *
 * 朝向：不是告示牌那种"永远面向玩家"的转法——整组眼球的姿态在**放置那一刻**
 * 就已定死（对准当时的放置者 + 随机扰动，存在方块实体里），之后不再随视角变化；
 * 会动的只有瞳孔。
 *
 * 每只眼两张面片：眼眶（用户提供的原图，一个像素不改）在前一层，
 * 瞳孔贴在眼眶前一点点，位置随"盯梢目标"或"乱转"平滑移动。
 * 瞳孔活动幅度按两张贴图的真实几何推导（瞳孔边缘到眼眶边缘的余量），
 * 虹膜可以滑到眼角；目标方向超出幅度时按**椭圆方向**顶边——
 * 偏移的横竖分量一起缩到极限上，而不是各自单独钳位，
 * 保证瞳孔永远"指着"目标所在的方位，不会斜到别处去。
 *
 * 盯梢目标是服务端选好的（Execution 优先 > View > 同级最先进入），
 * 这里只按同步来的实体 id 在客户端世界里找它、取头部插值坐标，
 * 把视线方向投影进眼眶平面得到瞳孔偏移；找不到目标就两列不同频率的
 * 正弦波让瞳孔在眼眶里到处乱转（每只眼相位不同，不会整齐划一）。
 *
 * 注意 1.21.8 的 VertexConsumerProvider：切换到另一图层时会把上一图层的缓冲区
 * 立即结束并绘制掉。所以按"贴图组"分组绘制——每组先取眼眶缓冲区画完本组所有
 * 眼眶，再取瞳孔缓冲区画本组所有瞳孔，绝不提前取出多张缓冲区攒着一起写，
 * 否则往已结束的缓冲区写顶点会抛 IllegalStateException: Not building! 而崩溃。
 */
public class GazeBlockEntityRenderer implements BlockEntityRenderer<GazeBlockEntity> {
    /** 瞳孔只允许在眼眶中央的安全区域内移动；眼眶的尖角/睫毛区域不算可视开口。 */
    private static final float PUPIL_SAFE_X = 0.38f;
    private static final float PUPIL_SAFE_Y = 0.30f;
    /** 瞳孔贴在眼眶前的距离（相对眼球大小再乘一档）。 */
    private static final float PUPIL_FORWARD = 0.02f;
    /** 平滑系数（每帧向目标偏移靠拢的比例）。 */
    private static final float SMOOTH = 0.18f;
    /** 水平最大视角：目标偏离眼球正前方 45° 时瞳孔才刚好扫到眼眶边（角度制）。 */
    private static final double MAX_ANGLE_X = Math.toRadians(45.0);
    /** 竖直最大视角：目标偏上/偏下 30° 时瞳孔到纵向极限。 */
    private static final double MAX_ANGLE_Y = Math.toRadians(30.0);
    /** 视角计算时"正前方至少按这么远算"，防止玩家贴脸时角度突变。 */
    private static final double MIN_LOOK_DIST = 0.4;

    public GazeBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(GazeBlockEntity be, float tickDelta, PoseStack matrices,
                       MultiBufferSource providers, int light, int overlay, Vec3 cameraPos) {
        ClientLevel world = (ClientLevel) be.getLevel();
        if (world == null) return;
        int count = be.getBlockState().getValue(GazeBlock.EYES);
        boolean crimson = be.getBlockState().getBlock() instanceof GazeBlock gazeBlock && gazeBlock.isCrimson();
        // 猩红凝视 = 原图整体乘一层猩红；目光 = 不染色，严格保持贴图原色
        int tintRed = 255;
        int tintGreen = crimson ? 48 : 255;
        int tintBlue = crimson ? 48 : 255;

        // 本格随机布局种子（放置时生成、随方块实体同步）
        long seed = be.getLayoutSeed();
        GazeLayout.Eye[] eyes = GazeLayout.layout(seed, count);

        // 目标头部（服务端已按优先级/进入顺序选好，这里只按 id 取坐标）
        Vec3 head = null;
        int targetId = be.getTargetEntityId();
        if (targetId >= 0) {
            Entity target = world.getEntity(targetId);
            if (target != null && !target.isRemoved() && target.isAlive()) {
                head = target.getPosition(tickDelta).add(0.0, target.getEyeHeight(), 0.0);
            }
        }

        // 眼球朝向：放置那一刻定死的姿态（偏航/俯仰/翻滚，见 GazeBlock#onPlaced），
        // 放下之后整组眼球不再转向——会动的只有瞳孔。
        // 局部坐标系：+Z = 眼球正面朝外，+X = 眼的"右"，+Y = 眼的"上"；
        // 平移 (0.5,0,0.5) 后局部原点在方块底心，眼球中心 = (x, y, z)。
        Quaternionf orient = new Quaternionf()
            .rotationYXZ(be.getGazeYaw(), be.getGazePitch(), be.getGazeRoll());
        Vector3f fwdV = orient.transformPositiveZ(new Vector3f());
        Vector3f rightV = orient.transformPositiveX(new Vector3f());
        Vector3f upV = orient.transformPositiveY(new Vector3f());
        Vec3 forward = new Vec3(fwdV.x, fwdV.y, fwdV.z);
        Vec3 right = new Vec3(rightV.x, rightV.y, rightV.z);
        Vec3 up = new Vec3(upV.x, upV.y, upV.z);
        Vec3 anchor = Vec3.atCenterOf(be.getBlockPos());   // 方块中心（局部原点在它底面）

        double time = world.getGameTime() + tickDelta;
        int phaseSeed = be.getBlockPos().hashCode();

        matrices.pushPose();
        matrices.translate(0.5, 0.0, 0.5);
        matrices.mulPose(orient);
        Matrix4f m = matrices.last().pose();

        // 先统一算好每只眼瞳孔的目标偏移并平滑推进（与图层无关，先做掉）。
        // 活动幅度按两张贴图的真实几何推导：瞳孔边缘到眼眶边缘的余量取一半再乘
        // 安全系数（杏仁形开口越靠眼角越窄，纵向再保守一档）——虹膜能一路滑到
        // 眼角，瞳孔的"注视方向"因此清晰可见，而不是原来那点几乎看不动的余量。
        for (int i = 0; i < count; i++) {
            GazeLayout.Eye e = eyes[i];
            GazeTextureSets.Set set = GazeTextureSets.set(e.set());
            // 先按矩形边界计算，再额外收进一档：真实眼眶是杏仁形/带刺形，
            // 矩形边缘并不等于安全开口；这个余量避免瞳孔越过眼眶轮廓。
            float travelX = e.size() * (1.0f - set.pupilWRel()) * 0.5f * PUPIL_SAFE_X;
            float travelY = e.size() * set.socketAspect() * (1.0f - set.pupilHRel()) * 0.5f * PUPIL_SAFE_Y;
            float goalX;
            float goalY;
            if (head != null) {
                // 眼球中心的世界坐标：方块底心 + 局部三轴偏移（与面片绘制同一套基）
                Vec3 eyePos = new Vec3(
                    anchor.x + right.x * e.x() + up.x * e.y() + forward.x * e.z(),
                    anchor.y + right.y * e.x() + up.y * e.y() + forward.y * e.z() - 0.5,
                    anchor.z + right.z * e.x() + up.z * e.y() + forward.z * e.z());
                Vec3 g = head.subtract(eyePos);
                double dz = g.dot(forward);
                double dx = g.dot(right);
                double dy = g.dot(up);
                // 把"目标在眼球局部系里的方位角"换算成瞳孔在眼眶里的偏移：
                // 偏离正前方 MAX_ANGLE_X/Y 以内从中心线性扫向边框，超出顶边。
                // 目标绕到眼球背后（dz<0）时 lookDist 退化为 MIN_LOOK_DIST，
                // atan2 让偏移直接落在 (dx,dy) 那一侧的边上——瞳孔"斜过头"看。
                double lookDist = Math.max(dz, MIN_LOOK_DIST);
                double tx = Math.atan2(dx, lookDist) / MAX_ANGLE_X;
                double ty = Math.atan2(dy, lookDist) / MAX_ANGLE_Y;
                // 椭圆整体钳位（而不是横竖各自独立钳位）：超出活动范围时两个分量
                // 一起等比缩回极限上，瞳孔永远"指着"目标所在方位，不会钳到
                // 斜角上看着像瞟别处——这就是这轮修的"瞳孔不锁人"的根因。
                double r = Math.hypot(tx, ty);
                if (r > 1.0) {
                    tx /= r;
                    ty /= r;
                }
                goalX = (float) (tx * travelX);
                goalY = (float) (ty * travelY);
            } else {
                // 无目标：两列不同频率的正弦叠加，瞳孔在眼眶里到处乱转
                double s1 = phase(phaseSeed, i, 0);
                double s2 = phase(phaseSeed, i, 1);
                double s3 = phase(phaseSeed, i, 2);
                goalX = (float) ((Math.sin(time * 0.11 + s1) + 0.55 * Math.sin(time * 0.29 + s2))
                    / 1.55 * travelX * 0.92);
                goalY = (float) ((Math.sin(time * 0.17 + s3) + 0.55 * Math.cos(time * 0.23 + s1))
                    / 1.55 * travelY * 0.92);
            }
            be.pupilX[i] += (goalX - be.pupilX[i]) * SMOOTH;
            be.pupilY[i] += (goalY - be.pupilY[i]) * SMOOTH;
        }

        // 按贴图组分组绘制：每组一趟眼眶、一趟瞳孔（见类注释的图层收尾问题）。
        // 面片只覆盖贴图里"图形实际占的矩形"，透明留白不画，size 就是眼球可见宽度。
        for (int setIdx = 0; setIdx < GazeTextureSets.count(); setIdx++) {
            GazeTextureSets.Set set = GazeTextureSets.set(setIdx);
            float aspect = set.socketAspect();

            VertexConsumer socketBuffer =
                providers.getBuffer(HiromagicRenderLayers.emissiveCutoutMipped(set.socket()));
            for (int i = 0; i < count; i++) {
                GazeLayout.Eye e = eyes[i];
                if (e.set() != setIdx) continue;
                float hw = e.size() / 2.0f;
                float hh = hw * aspect;
                drawQuad(socketBuffer, m,
                    e.x() - hw, e.y() - hh, e.x() + hw, e.y() + hh,
                    e.z(), set.su0(), set.su1(), set.sv1(), set.sv0(), tintRed, tintGreen, tintBlue, light);
            }

            VertexConsumer pupilBuffer =
                providers.getBuffer(HiromagicRenderLayers.emissiveCutoutMipped(set.pupil()));
            for (int i = 0; i < count; i++) {
                GazeLayout.Eye e = eyes[i];
                if (e.set() != setIdx) continue;
                float hw = e.size() * set.pupilWRel() / 2.0f;
                float hh = e.size() * aspect * set.pupilHRel() / 2.0f;
                // 瞳孔中心：眼眶中心 + 追踪/乱转偏移（pupilX/Y 已是相对眼眶中心的绝对偏移，
                // 正前方注视时瞳孔恰好落在眼眶正中，不再叠加贴图自身的构图偏差）
                float cx = e.x() + be.pupilX[i];
                float cy = e.y() + be.pupilY[i];
                drawQuad(pupilBuffer, m,
                    cx - hw, cy - hh, cx + hw, cy + hh,
                    e.z() + PUPIL_FORWARD, set.pu0(), set.pu1(), set.pv1(), set.pv0(), tintRed, tintGreen, tintBlue, light);
            }
        }
        matrices.popPose();
    }

    /** 在局部 XY 平面（法线 +Z）画一张贴图面片；坐标已是方块局部值，u0/u1/v0/v1 是裁剪框。 */
    private static void drawQuad(VertexConsumer c, Matrix4f m,
                                 float x1, float y1, float x2, float y2, float z,
                                 float u0, float u1, float v0, float v1,
                                 int red, int green, int blue, int light) {
        c.addVertex(m, x1, y2, z).setColor(red, green, blue, 255).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, x2, y2, z).setColor(red, green, blue, 255).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, x2, y1, z).setColor(red, green, blue, 255).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 0.0f, 1.0f);
        c.addVertex(m, x1, y1, z).setColor(red, green, blue, 255).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 0.0f, 1.0f);
    }

    /** 每只眼一个固定相位，乱转时各看各的方向。 */
    private static double phase(int seed, int eyeIndex, int channel) {
        long mixed = seed * 31L + eyeIndex * 131L + channel * 77L;
        return ((mixed % 628L) + 628L) / 100.0;
    }
}
