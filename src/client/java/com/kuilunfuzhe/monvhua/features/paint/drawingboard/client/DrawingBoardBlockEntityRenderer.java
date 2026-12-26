package com.kuilunfuzhe.monvhua.features.paint.drawingboard.client;

import com.kuilunfuzhe.monvhua.MonvhuaMod;
import com.kuilunfuzhe.monvhua.features.paint.drawingboard.DrawingBoardBlock;
import com.kuilunfuzhe.monvhua.features.paint.drawingboard.DrawingBoardBlockEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class DrawingBoardBlockEntityRenderer implements BlockEntityRenderer<DrawingBoardBlockEntity> {
    private static final float MIN_X = 3.0F / 16.0F;
    private static final float MAX_X = 13.0F / 16.0F;
    private static final float MIN_Y = 10.25607F / 16.0F;
    private static final float MAX_Y = 25.25607F / 16.0F;
    private static final float CANVAS_Z = 6.50F / 16.0F;
    private static final float PIVOT_X = 8.0F / 16.0F;
    private static final float PIVOT_Y = 15.30558F / 16.0F;
    private static final float PIVOT_Z = 8.58584F / 16.0F;
    private static final Map<Long, TextureEntry> TEXTURES = new HashMap<>();

    public DrawingBoardBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DrawingBoardBlockEntity entity, float tickDelta, PoseStack matrices,
                       MultiBufferSource vertexConsumers, int light, int overlay, Vec3 cameraPos) {
        BlockState state = entity.getBlockState();
        if (!state.hasProperty(DrawingBoardBlock.FACING)) {
            return;
        }
        TextureEntry entry = textureFor(entity);
        matrices.pushPose();
        matrices.translate(0.5F, 0.0F, 0.5F);
        matrices.mulPose(Axis.YP.rotationDegrees(yawFor(state.getValue(DrawingBoardBlock.FACING))));
        matrices.translate(-0.5F, 0.0F, -0.5F);
        matrices.translate(PIVOT_X, PIVOT_Y, PIVOT_Z);
        matrices.mulPose(Axis.XP.rotationDegrees(10.0F));
        matrices.translate(-PIVOT_X, -PIVOT_Y, -PIVOT_Z);

        PoseStack.Pose pose = matrices.last();
        VertexConsumer vertices = vertexConsumers.getBuffer(RenderType.entityCutoutNoCull(entry.id));
        vertex(vertices, pose, MIN_X, MAX_Y, CANVAS_Z, 1.0F, 0.0F);
        vertex(vertices, pose, MAX_X, MAX_Y, CANVAS_Z, 0.0F, 0.0F);
        vertex(vertices, pose, MAX_X, MIN_Y, CANVAS_Z, 0.0F, 1.0F);
        vertex(vertices, pose, MIN_X, MIN_Y, CANVAS_Z, 1.0F, 1.0F);
        matrices.popPose();
    }

    public static void clearTextures() {
        var manager = Minecraft.getInstance().getTextureManager();
        TEXTURES.values().forEach(entry -> manager.release(entry.id));
        TEXTURES.clear();
    }

    private static TextureEntry textureFor(DrawingBoardBlockEntity entity) {
        long key = entity.getBlockPos().asLong();
        TextureEntry entry = TEXTURES.get(key);
        if (entry == null) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MonvhuaMod.MOD_ID, "dynamic/drawing_board/" + key);
            entry = new TextureEntry(id);
            TEXTURES.put(key, entry);
        }
        if (entry.source.get() != entity || entry.version != entity.getVersion()) {
            entry.upload(entity.getCanvasWidth(), entity.getCanvasHeight(), entity.copyPixels());
            entry.version = entity.getVersion();
            entry.source = new java.lang.ref.WeakReference<>(entity);
        }
        return entry;
    }

    private static float yawFor(Direction facing) {
        return switch (facing) {
            case EAST -> 270.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        };
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        vertices.addVertex(pose.pose(), x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }

    private static final class TextureEntry {
        private final ResourceLocation id;
        private java.lang.ref.WeakReference<DrawingBoardBlockEntity> source = new java.lang.ref.WeakReference<>(null);
        private DynamicTexture texture;
        private int width = -1;
        private int height = -1;
        private int version = -1;

        private TextureEntry(ResourceLocation id) {
            this.id = id;
        }

        private void upload(int width, int height, int[] pixels) {
            int safeWidth = Math.max(1, width);
            int safeHeight = Math.max(1, height);
            NativeImage image = new NativeImage(safeWidth, safeHeight, false);
            for (int y = 0; y < safeHeight; y++) {
                for (int x = 0; x < safeWidth; x++) {
                    int index = y * safeWidth + x;
                    image.setPixel(x, y, index >= 0 && index < pixels.length ? pixels[index] : 0xFFFFFFFF);
                }
            }
            if (texture != null && (this.width != safeWidth || this.height != safeHeight)) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
                this.width = -1;
                this.height = -1;
            }
            if (texture == null) {
                texture = new DynamicTexture(() -> "monvhua drawing board " + id, image);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            } else {
                texture.setPixels(image);
                texture.upload();
            }
            this.width = safeWidth;
            this.height = safeHeight;
        }
    }
}
