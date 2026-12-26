package cn.blockforge.generated.modc6a83298.client;

import cn.blockforge.generated.modc6a83298.entity.BlackHoleOrbEntity;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalInt;

/**
 * 茈（管理员魔法一）的屏幕空间黑洞与引力透镜。
 *
 * 世界渲染结束后，这里把主帧缓冲的当前帧复制到临时纹理，再用全屏后处理着色器：
 * <ul>
 *   <li>把黑洞周围的真实背景做径向压缩和旋扭（真正的屏幕空间引力透镜）；</li>
 *   <li>绘制紫色黑洞本体、光子环、透镜环、吸积盘和外晕。</li>
 * </ul>
 * 实体渲染器现在只画融合期的蓝/红小球与白色闪光，不再在世界上画黑洞公告板。
 * 整个后处理只改变屏幕上的外观，服务端半径、碰撞、伤害和沿途清块均不受影响。
 */
public final class ChiLensPostRenderer {
    /**
     * 黑洞视觉效果相对服务端基础半径的放大倍率。
     * 只影响后处理绘制，不影响任何玩法逻辑。
     */
    private static final float LENS_RADIUS_SCALE = 2.0f;
    private static final double SEARCH_RADIUS = 192.0;

    private static TextureTarget sceneTarget;

    private ChiLensPostRenderer() {
    }

    /**
     * 每帧在世界渲染完成后调用。参数：
     * centerU / centerV 为屏幕 UV（原点在左下），radiusFrac 为屏幕高度比例，
     * phase 为 0..1 的动画相位。
     */
    private record Lens(float centerU, float centerV, float radiusFrac, float phase,
                        float strength, double distanceSq) {
    }

    public static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || context.camera() == null
                || !context.camera().isInitialized()
                || context.positionMatrix() == null || context.projectionMatrix() == null) {
            return;
        }

        float tickDelta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cameraPos = context.camera().getPosition();
        AABB search = new AABB(
            cameraPos.x - SEARCH_RADIUS, cameraPos.y - SEARCH_RADIUS, cameraPos.z - SEARCH_RADIUS,
            cameraPos.x + SEARCH_RADIUS, cameraPos.y + SEARCH_RADIUS, cameraPos.z + SEARCH_RADIUS
        );
        List<BlackHoleOrbEntity> orbs = client.level.getEntitiesOfClass(
            BlackHoleOrbEntity.class, search, entity -> !entity.isRemoved()
        );
        if (orbs.isEmpty()) {
            return;
        }

        Vec3 look = new Vec3(context.camera().getLookVector().x,
            context.camera().getLookVector().y, context.camera().getLookVector().z);
        Vec3 up = new Vec3(context.camera().getUpVector().x,
            context.camera().getUpVector().y, context.camera().getUpVector().z);
        List<Lens> lenses = collect(orbs, client, context, tickDelta, cameraPos, look, up);
        if (lenses.isEmpty()) {
            return;
        }
        lenses.sort(Comparator.comparingDouble(Lens::distanceSq).reversed());

        RenderTarget main = client.getMainRenderTarget();
        if (main == null || main.getColorTexture() == null || main.getColorTextureView() == null) {
            return;
        }
        TextureTarget scene = ensureSceneTarget(main);
        if (scene == null || scene.getColorTexture() == null || scene.getColorTextureView() == null) {
            return;
        }

        var encoder = RenderSystem.getDevice().createCommandEncoder();
        // copyTextureToTexture: source, destination, mip, dstX, dstY, srcX, srcY, width, height
        encoder.copyTextureToTexture(
            main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0,
            main.width, main.height
        );

        for (Lens lens : lenses) {
            GpuBuffer vertices = createFullscreenTriangle(lens);
            try (RenderPass pass = encoder.createRenderPass(
                    () -> "hiromagic Chi lens post",
                    main.getColorTextureView(),
                    OptionalInt.empty())) {
                pass.setPipeline(HiromagicRenderLayers.CHI_LENS_POST_PIPELINE);
                pass.setVertexBuffer(0, vertices);
                pass.bindSampler("SceneSampler", scene.getColorTextureView());
                pass.draw(0, 3);
            } finally {
                vertices.close();
            }
        }
    }

    private static List<Lens> collect(List<BlackHoleOrbEntity> orbs, Minecraft client,
                                      WorldRenderContext context, float tickDelta,
                                      Vec3 cameraPos, Vec3 look, Vec3 up) {
        List<Lens> result = new ArrayList<>();
        float phase = (client.level.getGameTime() % 1200L) / 1200.0f;
        for (BlackHoleOrbEntity orb : orbs) {
            float baseRadius;
            Vec3 center;
            float strength = 1.0f;
            if (orb.isCharging()) {
                float progress = Mth.clamp(orb.getChargeProgress(), 0.0f, 1.0f);
                baseRadius = BlackHoleOrbRenderer.chargeBlackHoleRadius(progress);
                if (baseRadius <= 0.02f) {
                    continue;
                }
                strength = Mth.clamp((progress - 0.44f) / 0.08f, 0.0f, 1.0f);
                Entity owner = client.level.getEntity(orb.getOwnerEntityId());
                if (owner == null) {
                    continue;
                }
                float anchorRadius = (float) BlackHoleOrbRenderer.chargeVisualRadius(progress);
                Vec3 eye = owner.getPosition(tickDelta)
                    .add(0.0, owner.getEyeHeight(), 0.0);
                Vec3 view = owner.calculateViewVector(owner.getXRot(tickDelta), owner.getYRot(tickDelta));
                center = eye.add(view.scale(1.7 + anchorRadius));
            } else {
                baseRadius = Math.max(0.12f, orb.getOrbRadius());
                center = orb.getPosition(tickDelta);
            }

            float visualRadius = baseRadius * LENS_RADIUS_SCALE;
            double distanceSq = center.distanceToSqr(cameraPos);
            if (distanceSq <= (double) visualRadius * visualRadius) {
                continue;
            }
            if (look.dot(center.subtract(cameraPos)) <= 0.0) {
                continue;
            }

            Vec3 centerProj = project(context, center);
            Vec3 topProj = project(context, center.add(up.scale(visualRadius)));
            Vec3 bottomProj = project(context, center.subtract(up.scale(visualRadius)));
            if (centerProj == null || topProj == null || bottomProj == null) {
                continue;
            }
            float radiusFrac = (float) (Math.abs(topProj.y - bottomProj.y) * 0.25);
            if (radiusFrac <= 0.0015f) {
                continue;
            }
            radiusFrac = Math.min(radiusFrac, 1.0f);

            result.add(new Lens(
                (float) (centerProj.x * 0.5 + 0.5),
                (float) (centerProj.y * 0.5 + 0.5),
                radiusFrac,
                phase,
                strength,
                distanceSq
            ));
        }
        return result;
    }

    /** 把世界坐标投影到 NDC。上下文矩阵与实体/气泡公告板使用同一套 1.21.8 相机矩阵。 */
    private static Vec3 project(WorldRenderContext context, Vec3 world) {
        Vec3 cameraPos = context.camera().getPosition();
        Matrix4f model = new Matrix4f(context.positionMatrix())
            .translate((float) (world.x - cameraPos.x),
                (float) (world.y - cameraPos.y),
                (float) (world.z - cameraPos.z));
        Matrix4f clip = new Matrix4f(context.projectionMatrix()).mul(model);
        Vector4f point = clip.transform(new Vector4f(0.0f, 0.0f, 0.0f, 1.0f));
        if (point.w <= 0.0001f) {
            return null;
        }
        return new Vec3(point.x / point.w, point.y / point.w, point.z / point.w);
    }

    private static TextureTarget ensureSceneTarget(RenderTarget main) {
        if (sceneTarget == null || sceneTarget.width != main.width || sceneTarget.height != main.height) {
            if (sceneTarget != null) {
                sceneTarget.destroyBuffers();
            }
            sceneTarget = new TextureTarget("hiromagic Chi lens scene", main.width, main.height, false);
            sceneTarget.setFilterMode(FilterMode.LINEAR);
        }
        return sceneTarget;
    }

    /**
     * 全屏三角形。UV0 存屏幕 UV 中心，Color 以两个字节存半径、一个字节存相位。
     * 半径使用 16 位精度，避免屏幕高度归一化的半径在低分辨率下出现明显台阶。
     */
    private static GpuBuffer createFullscreenTriangle(Lens lens) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(3 * 24).order(ByteOrder.nativeOrder());
        int radiusBits = Math.round(Mth.clamp(lens.radiusFrac(), 0.0f, 1.0f) * 65535.0f);
        int phaseByte = Math.round(Mth.clamp(lens.phase(), 0.0f, 1.0f) * 255.0f) & 0xFF;
        int strengthByte = Math.round(Mth.clamp(lens.strength(), 0.0f, 1.0f) * 255.0f) & 0xFF;
        int color = (strengthByte << 24)
            | (phaseByte << 16)
            | ((radiusBits & 0xFF) << 8)
            | ((radiusBits >>> 8) & 0xFF);
        putVertex(buffer, -1.0f, -1.0f, lens.centerU(), lens.centerV(), color);
        putVertex(buffer, 3.0f, -1.0f, lens.centerU(), lens.centerV(), color);
        putVertex(buffer, -1.0f, 3.0f, lens.centerU(), lens.centerV(), color);
        buffer.flip();
        return RenderSystem.getDevice().createBuffer(
            () -> "hiromagic Chi lens post vertices", 40, buffer
        );
    }

    private static void putVertex(ByteBuffer buffer, float x, float y,
                                  float centerU, float centerV, int color) {
        buffer.putFloat(x);
        buffer.putFloat(y);
        buffer.putFloat(0.0f);
        buffer.putFloat(centerU);
        buffer.putFloat(centerV);
        buffer.putInt(color);
    }
}
