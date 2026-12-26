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
import cn.blockforge.generated.modc6a83298.PerceptionStatePayload;
import cn.blockforge.generated.modc6a83298.PerceptionTargetsPayload;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 感知魔法的客户端状态与画面表现。
 *
 * · 能力一"模糊感知"：目标头顶一个始终朝向持有者的紫色半透明小方框。
 *   不测深度，所以墙挡不住；只有本机有目标清单，别人看不见。
 * · 能力二"魔女之息"：仍走原版发光（hasOutline 混入），判定用服务端目标清单。
 */
public final class PerceptionClientState {
    /** 一个感知目标：实体 id + 服务端给的位置兜底 + 视觉标记位。 */
    public record Target(int id, double x, double y, double z, int flags) {
    }

    /** 能力一：半透明紫填充 + 一圈深紫描边。 */
    private static final int MARKER_FILL_R = 180, MARKER_FILL_G = 92, MARKER_FILL_B = 232, MARKER_FILL_A = 153;
    private static final int MARKER_BORDER_R = 42, MARKER_BORDER_G = 18, MARKER_BORDER_B = 64, MARKER_BORDER_A = 204;
    /** 标记钉在头顶上方一点点（格）。 */
    private static final double MARKER_HEAD_CLEARANCE = 0.28;
    /** 方框在屏幕上大概保持这个世界尺寸（再按距离略放大，远了也能看见）。 */
    private static final float MARKER_HALF = 0.11f;
    private static final float MARKER_BORDER = 0.018f;

    private static final List<Target> TARGETS = new ArrayList<>();
    /** 能力二"魔女之息"目标 id（FLAG_OUTLINE）：hasOutline 混入按这张名单放行轮廓。 */
    private static final Set<Integer> OUTLINE_IDS = new HashSet<>();

    private static boolean allowed;
    /** 本机玩家是否带 Perception 标签（能力二轮廓的可见性开关，服务端权威同步）。 */
    private static boolean perceptionTagged;
    private static int reason;
    private static int selected = 1;
    private static int activeMask;
    private static int unlockedMask = 1 << 1;
    private static int energy = 1000;
    private static int energyMax = 1000;
    private static boolean depleted;
    private static int range1 = 15;
    private static int range2 = 10;
    private static int cost1 = 50;
    private static int cost2 = 100;
    private static int regen = 10;

    /** 世界渲染用的顶点缓冲，每帧 clear 复用，避免一直 new。 */
    private static final ByteBufferBuilder WORLD_ALLOCATOR = new ByteBufferBuilder(1024);

    private PerceptionClientState() {
    }

    // ---------------------------------------------------------------- 服务端同步入口

    public static void applyState(PerceptionStatePayload payload) {
        allowed = payload.allowed();
        perceptionTagged = payload.perceptionTagged();
        reason = payload.reason();
        selected = Mth.clamp(payload.selected(), 1, 2);
        activeMask = payload.activeMask();
        unlockedMask = payload.unlockedMask();
        energyMax = Math.max(1, payload.energyMax());
        energy = Mth.clamp(payload.energy(), 0, energyMax);
        depleted = payload.depleted();
        range1 = payload.range1();
        range2 = payload.range2();
        cost1 = payload.cost1();
        cost2 = payload.cost2();
        regen = payload.regen();
    }

    public static void applyTargets(PerceptionTargetsPayload payload) {
        TARGETS.clear();
        OUTLINE_IDS.clear();
        int size = Math.min(payload.entityIds().length, payload.flags().length);
        size = Math.min(size, payload.xs().length);
        size = Math.min(size, payload.ys().length);
        size = Math.min(size, payload.zs().length);
        for (int i = 0; i < size; i++) {
            int id = payload.entityIds()[i];
            int flags = payload.flags()[i];
            TARGETS.add(new Target(id, payload.xs()[i], payload.ys()[i], payload.zs()[i], flags));
            if ((flags & PerceptionTargetsPayload.FLAG_OUTLINE) != 0) OUTLINE_IDS.add(id);
        }
    }

    /** 退出世界/换档：清干净，不带进别的存档。 */
    public static void reset(ClientLevel world) {
        TARGETS.clear();
        OUTLINE_IDS.clear();
        activeMask = 0;
        allowed = false;
        depleted = false;
        energy = 1000;
    }

    // ---------------------------------------------------------------- 状态查询（轮盘 / HUD / 混入）

    public static boolean isAllowed() {
        return allowed;
    }

    /**
     * 能力二"魔女之息"的轮廓是否对本机可见：MinecraftClient#hasOutline 的混入调这里。
     *
     * 目标身上由服务端挂的原版同步效果 DEJA_VU 本身就是"被魔女之息注视"的权威标记：
     * 所有带 Perception 标签的玩家都能收到实体效果同步，因此按本地实体是否带这个效果
     * 判定，其他带标签的玩家也能看到轮廓（旧版只查施法者自己收到的目标清单，
     * 导致"带 Perception 标签的人可见"只对施法者本人成立）。
     */
    public static boolean canSeeDejaVuGlow(Entity entity) {
        if (!perceptionTagged || entity == null) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && entity.getId() == client.player.getId()) return false;
        return entity instanceof LivingEntity living && living.hasEffect(GeneratedMod.DEJA_VU);
    }

    public static int reason() {
        return reason;
    }

    public static int selected() {
        return selected;
    }

    /** 轮盘选完立刻本地更新选中项：右键开关包用本地值，不等服务端回包（回包会再校正）。 */
    public static void localSelect(int ability) {
        if (ability >= 1 && ability <= 2) selected = ability;
    }

    public static int activeMask() {
        return activeMask;
    }

    public static boolean isActive(int ability) {
        return ability >= 1 && ability <= 2 && (activeMask & (1 << ability)) != 0;
    }

    public static boolean hasAnyActive() {
        return activeMask != 0;
    }

    /** 分数够不够这一档（服务端算好后下发，客户端只负责压暗轮盘槽位）。 */
    public static boolean isUnlocked(int ability) {
        return ability >= 1 && ability <= 2 && (unlockedMask & (1 << ability)) != 0;
    }

    public static int energy() {
        return energy;
    }

    public static int energyMax() {
        return energyMax;
    }

    public static boolean isDepleted() {
        return depleted;
    }

    public static int regenPerSecond() {
        return regen;
    }

    /** 轮盘上的范围文字：服务端把 -1 当作"不限"下发。 */
    public static String rangeLabel(int ability) {
        int value = ability == 2 ? range2 : range1;
        return value < 0 ? "不限" : value + " 格";
    }

    /** 轮盘上的消耗文字：0 表示这一档不消耗能量。 */
    public static String costLabel(int ability) {
        int value = ability == 2 ? cost2 : cost1;
        return value <= 0 ? "不耗能量" : value + "/秒";
    }

    // ---------------------------------------------------------------- 每客户端 tick：世界失效时清空

    public static void tick(Minecraft client) {
        if (client.level == null) {
            TARGETS.clear();
            OUTLINE_IDS.clear();
        }
    }

    // ---------------------------------------------------------------- 世界渲染：能力一紫框

    /**
     * 挂在 WorldRenderEvents.LAST：整帧地形/水/生物都画完了，再盖我们的效果。
     * 只有持有者的客户端会走到这里（目标清单只同步给本机）。
     */
    public static void renderWorld(WorldRenderContext context) {
        if (TARGETS.isEmpty() || !isActive(1)) return;
        renderMarkersFrom(context, TARGETS);
    }

    /**
     * 画一组紫色方块标记（供别家复用：看守"监管"用的是同一套视觉）。
     * 调用方自己负责"该不该画"的把关，这里只管画。
     */
    public static void renderMarkersFrom(WorldRenderContext context, List<Target> targets) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || targets.isEmpty()) return;
        Camera camera = context.camera();
        if (camera == null || !camera.isInitialized()) return;

        float tickDelta = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 cam = camera.getPosition();
        // 1.21.8 的相机旋转在 RenderSystem 全局 model view 栈里，
        // 原版实体渲染的本地矩阵就是从单位阵开始的（相对相机坐标直接 translate）。
        // 这里再乘一次 context.positionMatrix() 会转两遍、位置全飘——不能用。
        PoseStack matrices = new PoseStack();

        MultiBufferSource.BufferSource immediate = MultiBufferSource.immediate(WORLD_ALLOCATOR);
        try {
            renderMarkers(client, matrices, immediate, camera, cam, tickDelta, targets);
            immediate.endBatch();
        } finally {
            WORLD_ALLOCATOR.clear();
        }
    }

    /**
     * 能力一：每个目标头顶一个始终朝向相机（也就是持有者）的半透明紫框。
     * 不测深度 → 隔墙也能看见。
     */
    private static void renderMarkers(Minecraft client, PoseStack matrices,
                                      MultiBufferSource.BufferSource immediate, Camera camera,
                                      Vec3 cam, float tickDelta, List<Target> targets) {
        VertexConsumer buffer = immediate.getBuffer(HiromagicRenderLayers.MARKER_QUAD);
        Quaternionf billboard = new Quaternionf(camera.rotation());
        for (Target target : targets) {
            if ((target.flags() & PerceptionTargetsPayload.FLAG_MARKER) == 0) continue;
            if (target.id() == client.player.getId()) continue;
            double x;
            double y;
            double z;
            Entity entity = client.level.getEntity(target.id());
            if (entity != null && !entity.isRemoved()) {
                Vec3 lerped = entity.getPosition(tickDelta);
                AABB shape = entity.getBoundingBox().move(
                    lerped.x - entity.getX(), lerped.y - entity.getY(), lerped.z - entity.getZ());
                x = (shape.minX + shape.maxX) / 2.0;
                y = shape.maxY + MARKER_HEAD_CLEARANCE;
                z = (shape.minZ + shape.maxZ) / 2.0;
            } else {
                x = target.x();
                y = target.y() + MARKER_HEAD_CLEARANCE;
                z = target.z();
            }
            double dx = x - cam.x;
            double dy = y - cam.y;
            double dz = z - cam.z;
            // 在相机背后就不必画了（方框会翻到镜头里）
            if (camera.getLookVector().dot((float) dx, (float) dy, (float) dz) <= 0.05f) continue;

            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float half = MARKER_HALF + dist * 0.012f;
            float border = MARKER_BORDER + dist * 0.002f;

            matrices.pushPose();
            matrices.translate(dx, dy, dz);
            matrices.mulPose(billboard);
            Matrix4f pose = matrices.last().pose();
            // 先画一圈略大的深紫边，再盖上半透明紫心，看起来就是带描边的方框
            quad(buffer, pose, half + border, MARKER_BORDER_R, MARKER_BORDER_G, MARKER_BORDER_B, MARKER_BORDER_A);
            quad(buffer, pose, half, MARKER_FILL_R, MARKER_FILL_G, MARKER_FILL_B, MARKER_FILL_A);
            matrices.popPose();
        }
        immediate.endBatch(HiromagicRenderLayers.MARKER_QUAD);
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, float half, int r, int g, int b, int a) {
        buffer.addVertex(pose, -half, half, 0.0f).setColor(r, g, b, a);
        buffer.addVertex(pose, half, half, 0.0f).setColor(r, g, b, a);
        buffer.addVertex(pose, half, -half, 0.0f).setColor(r, g, b, a);
        buffer.addVertex(pose, -half, -half, 0.0f).setColor(r, g, b, a);
    }

    // ---------------------------------------------------------------- HUD：能量条

    /** 感知能量条贴图：用户提供的眼睛 logo，192×54，绘制时缩到 96×27。 */
    private static final ResourceLocation PERCEPTION_ENERGY_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(cn.blockforge.generated.modc6a83298.GeneratedMod.MOD_ID, "textures/gui/perception_energy.png");
    private static final ResourceLocation PERCEPTION_ENERGY_DIM_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(cn.blockforge.generated.modc6a83298.GeneratedMod.MOD_ID, "textures/gui/perception_energy_dim.png");
    private static final int ENERGY_TEX_W = 192;
    private static final int ENERGY_TEX_H = 54;

    /**
     * 屏幕左下角的感知能量条：眼睛 logo 按能量百分比从左往右点亮，缺的部分是调灰半透明的底图。
     * 按用户要求：条子周围不画任何文字（能量数值、耗尽警示、回复速度都不要）。
     */
    public static void renderEnergyBar(GuiGraphics context, Minecraft client) {
        int barWidth = 96;
        int barHeight = 27;
        int x = 6;
        int y = client.getWindow().getGuiScaledHeight() - 62;
        float ratio = Mth.clamp(energy / (float) energyMax, 0.0f, 1.0f);

        // 先画整张调灰半透明底图：右边没能量的部分保持这个灰态（= 消耗掉的那部分）
        context.blit(RenderPipelines.GUI_TEXTURED, PERCEPTION_ENERGY_DIM_TEXTURE,
            x, y, 0.0F, 0.0F, barWidth, barHeight, ENERGY_TEX_W, ENERGY_TEX_H, ENERGY_TEX_W, ENERGY_TEX_H);
        // 再在左侧重叠全彩图：裁剪宽度就是当前能量百分比（从左往右恢复）
        int filled = Math.round(barWidth * ratio);
        if (filled > 0) {
            context.enableScissor(x, y, x + filled, y + barHeight);
            context.blit(RenderPipelines.GUI_TEXTURED, PERCEPTION_ENERGY_TEXTURE,
                x, y, 0.0F, 0.0F, barWidth, barHeight, ENERGY_TEX_W, ENERGY_TEX_H, ENERGY_TEX_W, ENERGY_TEX_H);
            context.disableScissor();
        }
    }
}
