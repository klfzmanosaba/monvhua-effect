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

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashSet;
import java.util.Set;

/**
 * 管理员魔法一·"物资透"的客户端状态与画面表现。
 *
 * 服务端每半秒把"周围哪些容器"的坐标清单只发给持有者本人；
 * 这里在每个容器方块的六条棱上画白色描边（外加一层很淡的白面），
 * 走的是和感知紫框同一条"不测深度"管线——所以墙挡不住它，
 * 效果类似原版发光：隔着墙体也能看见容器的轮廓，但只作用于容器。
 */
public final class AdminClientState {
    /** 描边：亮白。 */
    private static final int EDGE_R = 240, EDGE_G = 248, EDGE_B = 255, EDGE_A = 224;
    /** 淡面：几乎透明的白，让整块容器在墙上"透"出一层光。 */
    private static final int FILL_A = 26;
    /** 描边厚度与外扩（格）：外扩一点点，棱线不会被方块自己的贴面压没。 */
    private static final float EDGE_T = 0.05f;
    private static final float EDGE_PAD = 0.006f;
    /** 坐标清单可能因换维度短暂滞后：超过这个距离的旧坐标直接不画。 */
    private static final double MAX_DRAW_DIST_SQ = 48.0 * 48.0;

    /** 当前要描边的容器坐标（BlockPos.asLong 打包）。 */
    private static final Set<Long> CONTAINERS = new HashSet<>();

    /** 世界渲染用的顶点缓冲，每帧 clear 复用，避免一直 new。 */
    private static final ByteBufferBuilder WORLD_ALLOCATOR = new ByteBufferBuilder(4096);

    private AdminClientState() {
    }

    // ---------------------------------------------------------------- 服务端同步入口

    public static void applyPositions(long[] positions) {
        CONTAINERS.clear();
        for (long packed : positions) CONTAINERS.add(packed);
    }

    /** 关闭/断线/物资透被收走：清干净。 */
    public static void reset() {
        CONTAINERS.clear();
    }

    public static boolean isActive() {
        return !CONTAINERS.isEmpty();
    }

    // ---------------------------------------------------------------- 每客户端 tick

    /** 世界失效（退档/换服）时清空本地容器清单。 */
    public static void tick(Minecraft client) {
        if (client.level == null && !CONTAINERS.isEmpty()) CONTAINERS.clear();
    }

    // ---------------------------------------------------------------- 世界渲染

    /**
     * 挂在 WorldRenderEvents.LAST：地形/生物都画完后再盖描边。
     * 清单只同步给持有者，因此只有他自己看得见。
     */
    public static void renderWorld(WorldRenderContext context) {
        if (CONTAINERS.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        Camera camera = context.camera();
        if (camera == null || !camera.isInitialized()) return;

        Vec3 cam = camera.getPosition();
        // 与感知紫框同理：1.21.8 的相机旋转在 RenderSystem 全局矩阵里，
        // 本地矩阵从单位阵开始，只做"相对相机"的平移即可。
        PoseStack matrices = new PoseStack();
        MultiBufferSource.BufferSource immediate = MultiBufferSource.immediate(WORLD_ALLOCATOR);
        try {
            VertexConsumer buffer = immediate.getBuffer(HiromagicRenderLayers.MARKER_QUAD);
            for (long packed : CONTAINERS) {
                BlockPos pos = BlockPos.of(packed);
                double dx = pos.getX() - cam.x;
                double dy = pos.getY() - cam.y;
                double dz = pos.getZ() - cam.z;
                if (dx * dx + dy * dy + dz * dz > MAX_DRAW_DIST_SQ) continue;
                matrices.pushPose();
                matrices.translate(dx, dy, dz);
                Matrix4f pose = matrices.last().pose();
                drawContainerBox(buffer, pose);
                matrices.popPose();
            }
            immediate.endBatch(HiromagicRenderLayers.MARKER_QUAD);
        } finally {
            WORLD_ALLOCATOR.clear();
        }
    }

    /**
     * 一个容器的描边框：六个面各画一层极淡的白面 + 四条贴边白带。
     * 每个面都带边带，从任何角度看，12 条棱都由相邻两面各盖一段，
     * 拼起来就是完整一圈"发光轮廓"。
     */
    private static void drawContainerBox(VertexConsumer buffer, Matrix4f pose) {
        float min = -EDGE_PAD;
        float max = 1.0f + EDGE_PAD;
        for (int axis = 0; axis < 3; axis++) {
            for (int side = 0; side < 2; side++) {
                float fixed = side == 0 ? min : max;
                quadOnFace(buffer, pose, axis, fixed, min, min, max, max, 255, 255, 255, FILL_A);
                float lo = min + EDGE_T;
                float hi = max - EDGE_T;
                // 四条边带：上下（沿 u 走向）、左右（沿 v 走向）
                quadOnFace(buffer, pose, axis, fixed, min, min, max, lo, EDGE_R, EDGE_G, EDGE_B, EDGE_A);
                quadOnFace(buffer, pose, axis, fixed, min, hi, max, max, EDGE_R, EDGE_G, EDGE_B, EDGE_A);
                quadOnFace(buffer, pose, axis, fixed, min, min, lo, max, EDGE_R, EDGE_G, EDGE_B, EDGE_A);
                quadOnFace(buffer, pose, axis, fixed, hi, min, max, max, EDGE_R, EDGE_G, EDGE_B, EDGE_A);
            }
        }
    }

    /** 在 axis 轴固定为 fixed 的平面上，画一个 u∈[u0,u1]、v∈[v0,v1] 的矩形。 */
    private static void quadOnFace(VertexConsumer buffer, Matrix4f pose, int axis, float fixed,
                                   float u0, float v0, float u1, float v1, int r, int g, int b, int a) {
        int uAxis = (axis + 1) % 3;
        int vAxis = (axis + 2) % 3;
        corner(buffer, pose, axis, fixed, uAxis, u0, vAxis, v0, r, g, b, a);
        corner(buffer, pose, axis, fixed, uAxis, u1, vAxis, v0, r, g, b, a);
        corner(buffer, pose, axis, fixed, uAxis, u1, vAxis, v1, r, g, b, a);
        corner(buffer, pose, axis, fixed, uAxis, u0, vAxis, v1, r, g, b, a);
    }

    private static void corner(VertexConsumer buffer, Matrix4f pose, int axis, float fixed,
                               int uAxis, float u, int vAxis, float v, int r, int g, int b, int a) {
        float[] p = {0.0f, 0.0f, 0.0f};
        p[axis] = fixed;
        p[uAxis] = u;
        p[vAxis] = v;
        buffer.addVertex(pose, p[0], p[1], p[2]).setColor(r, g, b, a);
    }
}
