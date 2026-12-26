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

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 灭世魔女·血色天：信标贯天、血色自插入点向外扩散的天穹渲染。
 *
 * 原版天空其实是一张盖在玩家头顶、y=16、半径 512 的纯色平面圆盘（三角扇），
 * 所以这里沿同一张平面画自己的"血色污染"网格：按"眼睛到该顶点的方向"与
 * "眼睛到信标插入点的方向"的夹角逐顶点上色，扩散就是角度——从插入点向外
 * 推出一圈软边血色环，直到漫过圆盘边缘、污染整片天空。
 * 圆盘之下不画：地面被地形挡住就跟原版天空同一套遮挡关系。
 *
 * 提交时刻挂在 SkyRendering.renderTopSky 之后（天空 pass 内部）：
 * 画在天空底色之上、地形与日月星辰之下，深度完全不用管。
 * 顺带画一道从施法者头顶插向插入点的血色信标光柱，扩散接近完成时淡出。
 */
public final class BloodSkyDome {
    /** 与原版天空圆盘一致的平面参数：眼上方 16 格、半径 512。 */
    private static final float DISK_Y = 16.0f;
    private static final float DISK_R = 512.0f;
    private static final int SEGS = 72;
    private static final int RINGS = 28;
    /** 扩散前锋软环带的基准半宽（天空平面上的格数，实际会按圆盘尺度缩放）。 */
    private static final float BAND_D = 40.0f;

    private static GpuBuffer vertexBuffer;
    /** 复用同一块原生内存，避免每帧 new BufferAllocator 造成的内存泄漏。 */
    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(256 * 1024);

    private static final float[] RADII = new float[RINGS + 1];
    private static final float[] COS = new float[SEGS + 1];
    private static final float[] SIN = new float[SEGS + 1];
    static {
        // 环半径按幂律在圆盘中心附近加密：血色从那里开始推，起步阶段要细。
        for (int k = 0; k <= RINGS; k++) {
            RADII[k] = DISK_R * (float) Math.pow(k / (double) RINGS, 2.3);
        }
        for (int i = 0; i <= SEGS; i++) {
            double a = i * 2.0 * Math.PI / SEGS;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    private BloodSkyDome() {
    }

    /** 每帧在天空 pass 里调用一次；血色为 0 时几乎零开销。 */
    public static void render() {
        float intensity = BloodSkyState.currentIntensity();
        if (intensity <= 0.004f || !BloodSkyState.hasOrigin()) return;
        float coverage = BloodSkyState.currentCoverage();

        Minecraft client = Minecraft.getInstance();
        if (client.gameRenderer == null || client.getMainRenderTarget() == null) return;
        Vec3 cam = client.gameRenderer.getMainCamera().getPosition();

        // 信标插入点：施法者正上方、落在天空圆盘上的那一点（眼睛坐标系，+Y 为天顶）。
        float bx = (float) (BloodSkyState.originX() - cam.x);
        float bz = (float) (BloodSkyState.originZ() - cam.z);
        float by = (float) (BloodSkyState.originY() - cam.y);

        // 扩散在天空平面上量：前锋从插入点推出，coverage=1 时正好够到圆盘最远的一角。
        // 用平面距离而不是角度，才不会出现"施法者站得远、半天染不上色"的怪事。
        float reach = 0f;
        for (int i = 0; i < SEGS; i += 4) {
            float dx = DISK_R * COS[i] - bx;
            float dz = DISK_R * SIN[i] - bz;
            float d = (float) Math.sqrt((double) dx * dx + (double) dz * dz);
            if (d > reach) reach = d;
        }
        if (reach < 1.0f) return;
        float edge = coverage * (reach + BAND_D * 2.0f);
        // 软环带宽度随圆盘尺度走：站得远晕染范围也跟着变大，边界不会变成一条生硬的线。
        float band = Mth.clamp(reach * 0.14f, 8.0f, 140.0f);

        // 光柱只在施法者在天空平面以下、且扩散还没完成时画。四个立面：芯×2 + 宽晕×2，
        // 每个立面一个四边形 = 6 顶点。beamVerts 必须与实发数量严格一致，否则 draw 会读到脏顶点。
        boolean beam = by < DISK_Y - 0.5f && intensity * Mth.clamp(1.0f - coverage * 1.18f, 0f, 1f) > 0.01f;
        int diskVerts = RINGS * SEGS * 6;
        int beamVerts = beam ? 4 * 6 : 0;
        int total = diskVerts + beamVerts;

        ALLOCATOR.clear();
        BufferBuilder buf = new BufferBuilder(ALLOCATOR,
            VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        for (int k = 0; k < RINGS; k++) {
            float r0 = RADII[k];
            float r1 = RADII[k + 1];
            for (int i = 0; i < SEGS; i++) {
                float c00x = r0 * COS[i],     c00z = r0 * SIN[i];
                float c01x = r0 * COS[i + 1], c01z = r0 * SIN[i + 1];
                float c11x = r1 * COS[i + 1], c11z = r1 * SIN[i + 1];
                float c10x = r1 * COS[i],     c10z = r1 * SIN[i];
                quad(buf,
                    c00x, DISK_Y, c00z, colorAt(c00x, c00z, bx, bz, edge, band, intensity),
                    c01x, DISK_Y, c01z, colorAt(c01x, c01z, bx, bz, edge, band, intensity),
                    c11x, DISK_Y, c11z, colorAt(c11x, c11z, bx, bz, edge, band, intensity),
                    c10x, DISK_Y, c10z, colorAt(c10x, c10z, bx, bz, edge, band, intensity));
            }
        }

        if (beam) {
            float beamA = intensity * Mth.clamp(1.0f - coverage * 1.18f, 0.0f, 1.0f);
            float baseY = by + 0.2f;
            // 芯柱：两条正交立面；外晕：更宽更淡的两条。底部亮、柱顶渐隐。
            beamQuad(buf, bx, baseY, bz, 1.4f, beamA, true);
            beamQuad(buf, bx, baseY, bz, 1.4f, beamA, false);
            beamQuad(buf, bx, baseY, bz, 4.2f, beamA * 0.3f, true);
            beamQuad(buf, bx, baseY, bz, 4.2f, beamA * 0.3f, false);
        }

        GpuBuffer vb;
        try (MeshData built = buf.buildOrThrow()) {
            GpuBuffer old = vertexBuffer;
            vb = RenderSystem.getDevice().createBuffer(
                () -> "hiromagic blood sky dome",
                GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST,
                built.vertexBuffer());
            vertexBuffer = vb;
            if (old != null) old.close();
        }

        // 与原版天空同一条提交路径：主帧缓冲、DynamicTransforms 里给单位色。
        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(
            RenderSystem.getModelViewMatrix(),
            new Vector4f(1.0f, 1.0f, 1.0f, 1.0f),
            new Vector3f(0.0f, 0.0f, 0.0f),
            new Matrix4f(),
            0.0f);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "hiromagic blood sky",
            client.getMainRenderTarget().getColorTextureView(),
            OptionalInt.empty(),
            client.getMainRenderTarget().getDepthTextureView(),
            OptionalDouble.empty())) {
            pass.setPipeline(HiromagicRenderLayers.BLOOD_SKY_PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            pass.setVertexBuffer(0, vb);
            pass.draw(0, total);
        }
    }

    /** 顶点染色：按该顶点到信标插入点的平面距离、相对扩散前锋算 alpha，前锋上叠一条高亮血线。 */
    private static int colorAt(float x, float z, float bx, float bz, float edge, float band, float intensity) {
        float dx = x - bx;
        float dz = z - bz;
        float dist = (float) Math.sqrt((double) dx * dx + (double) dz * dz);
        float d = (edge - dist) / band + 0.5f;
        if (d <= 0.0f) return 0x00000000;
        float c = Math.min(d, 1.0f);
        float s = c * c * (3.0f - 2.0f * c); // smoothstep：前锋软边
        float glow = 1.0f - Math.abs(c * 2.0f - 1.0f);
        glow = glow * glow * 0.85f;
        float r = BloodSkyState.BLOOD_R + (BloodSkyState.EDGE_R - BloodSkyState.BLOOD_R) * glow;
        float g = BloodSkyState.BLOOD_G + (BloodSkyState.EDGE_G - BloodSkyState.BLOOD_G) * glow;
        float b = BloodSkyState.BLOOD_B + (BloodSkyState.EDGE_B - BloodSkyState.BLOOD_B) * glow;
        float a = s * intensity;
        int ai = (int) (255.0f * a);
        if (ai <= 0) return 0x00000000;
        return (ai << 24)
            | ((int) (255.0f * Math.min(r, 1.0f)) << 16)
            | ((int) (255.0f * Math.min(g, 1.0f)) << 8)
            | (int) (255.0f * Math.min(b, 1.0f));
    }

    private static void quad(BufferBuilder buf,
                             float x0, float y0, float z0, int argb0,
                             float x1, float y1, float z1, int argb1,
                             float x2, float y2, float z2, int argb2,
                             float x3, float y3, float z3, int argb3) {
        v(buf, x0, y0, z0, argb0);
        v(buf, x1, y1, z1, argb1);
        v(buf, x2, y2, z2, argb2);
        v(buf, x0, y0, z0, argb0);
        v(buf, x2, y2, z2, argb2);
        v(buf, x3, y3, z3, argb3);
    }

    private static void v(BufferBuilder buf, float x, float y, float z, int argb) {
        buf.addVertex(x, y, z)
            .setColor((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF);
    }

    /** 光柱的一个立面（alongX=true 沿 X 展开，false 沿 Z），从施法者头顶到天空圆盘。 */
    private static void beamQuad(BufferBuilder buf, float bx, float baseY, float bz,
                                 float halfW, float alphaScale, boolean alongX) {
        int aBase = (int) (255.0f * Mth.clamp(alphaScale, 0.0f, 1.0f));
        int aTop = (int) (255.0f * Mth.clamp(alphaScale * 0.35f, 0.0f, 1.0f));
        float dx = alongX ? halfW : 0.0f;
        float dz = alongX ? 0.0f : halfW;
        quad(buf,
            bx - dx, baseY, bz - dz, fade(aBase),
            bx + dx, baseY, bz + dz, fade(aBase),
            bx + dx, DISK_Y, bz + dz, fade(aTop),
            bx - dx, DISK_Y, bz - dz, fade(aTop));
    }

    /** 光柱的绯红芯色 255,92,100 配指定 alpha。 */
    private static int fade(int alpha) {
        return (alpha << 24) | (255 << 16) | (92 << 8) | 100;
    }
}
