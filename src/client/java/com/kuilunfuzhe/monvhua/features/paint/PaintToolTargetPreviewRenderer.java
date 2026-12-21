package com.kuilunfuzhe.monvhua.features.paint;

import com.kuilunfuzhe.monvhua.item.modblock.ModBlocks;
import com.kuilunfuzhe.monvhua.item.paint.PaintBrushItem;
import com.kuilunfuzhe.monvhua.item.paint.PaintItems;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class PaintToolTargetPreviewRenderer {
    private static final double RAY_DISTANCE = 64.0D;
    private static final double PIXEL_SIZE = 1.0D / PaintOverlayStore.SIZE;
    private static final int VALID_FILL = 0x22FFD34A;
    private static final int INVALID_FILL = 0x22FF3B30;

    private PaintToolTargetPreviewRenderer() {
    }

    public static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || client.player == null
                || context.matrixStack() == null || context.consumers() == null) {
            return;
        }
        PaintOverlayClient.EditorTool tool = currentTool(client);
        if (!isPreviewTool(tool)) {
            return;
        }
        BlockHitResult hit = currentBlockHit(client);
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        boolean valid = isPaintableBlock(client, pos);
        Vec3 camera = context.camera().getPosition();
        Matrix4f matrix = context.matrixStack().last().pose();
        VertexConsumer vertices = context.consumers().getBuffer(PaintRenderLayers.paintOverlay());
        int color = valid ? VALID_FILL : INVALID_FILL;
        if (tool == PaintOverlayClient.EditorTool.ERASER && PaintOverlayClient.eraserFaceMode()) {
            appendFaceModeDisk(vertices, matrix, camera, pos, hit.getDirection(),
                    PaintOverlayClient.selectedRadius(PaintOverlayClient.EditorTool.ERASER), color);
            return;
        }
        int radius = previewRadiusPixels(tool);
        if (radius <= PaintOverlayFeature.MIN_RADIUS) {
            appendSinglePixel(vertices, matrix, camera, pos, hit.getDirection(), hit.getLocation(), color);
            return;
        }
        VoxelCubeMesh mesh = VoxelCubeMesh.forRadius(radius);
        Vec3 center = hit.getLocation();
        double x = center.x - camera.x;
        double y = center.y - camera.y;
        double z = center.z - camera.z;
        appendVoxelCube(vertices, matrix, x, y, z, mesh, color);
    }

    private static PaintOverlayClient.EditorTool currentTool(Minecraft client) {
        if (client.screen instanceof PaintEditorScreen screen) {
            return screen.previewTool();
        }
        if (client.screen != null) {
            return PaintOverlayClient.EditorTool.NONE;
        }
        if (isHolding(client.player.getMainHandItem(), PaintItems.ERASER)
                || isHolding(client.player.getOffhandItem(), PaintItems.ERASER)) {
            return PaintOverlayClient.EditorTool.ERASER;
        }
        if (isHolding(client.player.getMainHandItem(), PaintItems.PAINT_SPRAY_CAN)
                || isHolding(client.player.getOffhandItem(), PaintItems.PAINT_SPRAY_CAN)) {
            return PaintOverlayClient.EditorTool.SPRAY;
        }
        if (isHolding(client.player.getMainHandItem(), PaintItems.PAINT_BRUSH)
                || isHolding(client.player.getOffhandItem(), PaintItems.PAINT_BRUSH)) {
            return PaintOverlayClient.EditorTool.BRUSH;
        }
        return PaintOverlayClient.EditorTool.NONE;
    }

    private static boolean isHolding(ItemStack stack, net.minecraft.world.item.Item item) {
        return stack != null && stack.getItem() == item;
    }

    private static boolean isPreviewTool(PaintOverlayClient.EditorTool tool) {
        return tool == PaintOverlayClient.EditorTool.BRUSH
                || tool == PaintOverlayClient.EditorTool.ERASER
                || tool == PaintOverlayClient.EditorTool.SPRAY;
    }

    private static BlockHitResult currentBlockHit(Minecraft client) {
        if (client.screen instanceof PaintEditorScreen screen) {
            if (!screen.previewMouseTargetsWorld()) {
                return null;
            }
            Ray ray = screenRay(client, screen.previewMouseX(), screen.previewMouseY(),
                    client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
            return raycastBlock(client, ray);
        }
        return client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static boolean isPaintableBlock(Minecraft client, BlockPos pos) {
        if (client.level == null) {
            return false;
        }
        if (client.level.getBlockState(pos).getBlock() == ModBlocks.DRAWING_BOARD
                || client.level.getBlockState(pos).getBlock() == PaintItems.PAINT_BUCKET_BLOCK) {
            return false;
        }
        return PaintOverlayFeature.canPlacePaint(client.level, pos);
    }

    private static int previewRadiusPixels(PaintOverlayClient.EditorTool tool) {
        return Mth.clamp(PaintOverlayClient.selectedRadius(tool),
                PaintOverlayFeature.MIN_RADIUS, PaintOverlayFeature.MAX_MANUAL_RADIUS);
    }

    private static BlockHitResult raycastBlock(Minecraft client, Ray ray) {
        if (client.level == null || client.player == null || ray == null) {
            return null;
        }
        HitResult hit = client.level.clip(new ClipContext(
                ray.start(),
                ray.end(),
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                client.player
        ));
        return hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK ? blockHit : null;
    }

    private static Ray screenRay(Minecraft client, double mouseX, double mouseY, int width, int height) {
        if (client == null || client.player == null || width <= 0 || height <= 0 || mouseX < 0.0D || mouseY < 0.0D) {
            return null;
        }
        Vec3 direction = screenDirection(client, mouseX, mouseY, width, height);
        if (direction == null) {
            return null;
        }
        Vec3 start = client.gameRenderer.getMainCamera().getPosition();
        return new Ray(start, start.add(direction.scale(RAY_DISTANCE)));
    }

    private static Vec3 screenDirection(Minecraft client, double mouseX, double mouseY, int width, int height) {
        Camera camera = client.gameRenderer.getMainCamera();
        double ndcX = Mth.clamp((mouseX / width - 0.5D) * 2.0D, -1.0D, 1.0D);
        double ndcY = Mth.clamp((0.5D - mouseY / height) * 2.0D, -1.0D, 1.0D);
        Vec3 cameraPos = camera.getPosition();
        Vec3 forward = new Vec3(camera.getLookVector()).normalize();
        Vec3 right = new Vec3(camera.getLeftVector()).normalize();
        Vec3 up = new Vec3(camera.getUpVector()).normalize();
        double sampleDistance = 8.0D;
        Vec3 centerWorld = cameraPos.add(forward.scale(sampleDistance));
        Vec3 center = client.gameRenderer.projectPointToScreen(centerWorld);
        Vec3 rightPoint = client.gameRenderer.projectPointToScreen(centerWorld.add(right.scale(sampleDistance)));
        Vec3 upPoint = client.gameRenderer.projectPointToScreen(centerWorld.add(up.scale(sampleDistance)));
        double rightScale = rightPoint.x - center.x;
        double upScale = upPoint.y - center.y;
        if (!Double.isFinite(rightScale) || !Double.isFinite(upScale)
                || Math.abs(rightScale) <= 1.0E-6D || Math.abs(upScale) <= 1.0E-6D) {
            return camera.getNearPlane().getPointOnPlane((float) ndcX, (float) ndcY).normalize();
        }
        Vec3 target = centerWorld
                .add(right.scale((ndcX - center.x) / rightScale * sampleDistance))
                .add(up.scale((ndcY - center.y) / upScale * sampleDistance));
        return target.subtract(cameraPos).normalize();
    }

    private static void appendVoxelCube(VertexConsumer vertices, Matrix4f matrix,
                                        double centerX, double centerY, double centerZ,
                                        VoxelCubeMesh mesh, int color) {
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            int index = vertex * 3;
            vertices.addVertex(matrix,
                        (float) (centerX + mesh.position(index) * PIXEL_SIZE),
                        (float) (centerY + mesh.position(index + 1) * PIXEL_SIZE),
                        (float) (centerZ + mesh.position(index + 2) * PIXEL_SIZE))
                .setColor((color >>> 16) & 0xFF, (color >>> 8) & 0xFF, color & 0xFF, (color >>> 24) & 0xFF)
                .setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(mesh.normal(index), mesh.normal(index + 1), mesh.normal(index + 2));
        }
    }

    private static void appendSinglePixel(VertexConsumer vertices, Matrix4f matrix, Vec3 camera,
                                          BlockPos pos, Direction face, Vec3 hitPos, int color) {
        int[] pixel = PaintBrushItem.getPixel(hitPos, pos, face);
        Vec3 normal = normal(face);
        Vec3 offset = normal.scale(0.006D);
        Vec3 p00 = pixelPoint(pos, face, pixel[0], pixel[1]).add(offset);
        Vec3 p10 = pixelPoint(pos, face, pixel[0] + 1, pixel[1]).add(offset);
        Vec3 p11 = pixelPoint(pos, face, pixel[0] + 1, pixel[1] + 1).add(offset);
        Vec3 p01 = pixelPoint(pos, face, pixel[0], pixel[1] + 1).add(offset);
        appendQuad(vertices, matrix, camera, p00, p10, p11, p01, normal, color);
    }

    private static Vec3 pixelPoint(BlockPos pos, Direction face, int edgeX, int edgeY) {
        double u = Mth.clamp(edgeX * PIXEL_SIZE, 0.0D, 1.0D);
        double v = Mth.clamp(edgeY * PIXEL_SIZE, 0.0D, 1.0D);
        double minX = pos.getX();
        double minY = pos.getY();
        double minZ = pos.getZ();
        double maxX = minX + 1.0D;
        double maxY = minY + 1.0D;
        double maxZ = minZ + 1.0D;
        return switch (face) {
            case UP -> new Vec3(minX + u, maxY, minZ + v);
            case DOWN -> new Vec3(minX + u, minY, maxZ - v);
            case NORTH -> new Vec3(maxX - u, maxY - v, minZ);
            case SOUTH -> new Vec3(minX + u, maxY - v, maxZ);
            case WEST -> new Vec3(minX, maxY - v, minZ + u);
            case EAST -> new Vec3(maxX, maxY - v, maxZ - u);
        };
    }

    private static void appendQuad(VertexConsumer vertices, Matrix4f matrix, Vec3 camera,
                                   Vec3 p00, Vec3 p10, Vec3 p11, Vec3 p01,
                                   Vec3 normal, int color) {
        double orientation = p10.subtract(p00).cross(p11.subtract(p00)).dot(normal);
        if (orientation < 0.0D) {
            appendVertex(vertices, matrix, camera, p00, normal, color);
            appendVertex(vertices, matrix, camera, p01, normal, color);
            appendVertex(vertices, matrix, camera, p11, normal, color);
            appendVertex(vertices, matrix, camera, p00, normal, color);
            appendVertex(vertices, matrix, camera, p11, normal, color);
            appendVertex(vertices, matrix, camera, p10, normal, color);
            return;
        }
        appendVertex(vertices, matrix, camera, p00, normal, color);
        appendVertex(vertices, matrix, camera, p10, normal, color);
        appendVertex(vertices, matrix, camera, p11, normal, color);
        appendVertex(vertices, matrix, camera, p00, normal, color);
        appendVertex(vertices, matrix, camera, p11, normal, color);
        appendVertex(vertices, matrix, camera, p01, normal, color);
    }

    private static void appendFaceModeDisk(VertexConsumer vertices, Matrix4f matrix, Vec3 camera,
                                           BlockPos pos, Direction face, int radius, int color) {
        int blockRadius = Math.max(0, Mth.clamp(radius,
                PaintOverlayFeature.MIN_RADIUS, PaintOverlayFeature.MAX_MANUAL_RADIUS) - 1);
        double diskRadius = blockRadius + 0.5D;
        Vec3 normal = normal(face);
        Vec3 u = faceU(face);
        Vec3 v = faceV(face);
        Vec3 center = faceCenter(pos, face).add(normal.scale(0.006D));
        int segments = 64;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            Vec3 p0 = center;
            Vec3 p1 = center.add(u.scale(Math.cos(a0) * diskRadius)).add(v.scale(Math.sin(a0) * diskRadius));
            Vec3 p2 = center.add(u.scale(Math.cos(a1) * diskRadius)).add(v.scale(Math.sin(a1) * diskRadius));
            appendVertex(vertices, matrix, camera, p0, normal, color);
            appendVertex(vertices, matrix, camera, p1, normal, color);
            appendVertex(vertices, matrix, camera, p2, normal, color);
        }
    }

    private static Vec3 faceCenter(BlockPos pos, Direction face) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        return switch (face) {
            case DOWN -> new Vec3(x, pos.getY(), z);
            case UP -> new Vec3(x, pos.getY() + 1.0D, z);
            case NORTH -> new Vec3(x, y, pos.getZ());
            case SOUTH -> new Vec3(x, y, pos.getZ() + 1.0D);
            case WEST -> new Vec3(pos.getX(), y, z);
            case EAST -> new Vec3(pos.getX() + 1.0D, y, z);
        };
    }

    private static Vec3 normal(Direction face) {
        return new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
    }

    private static Vec3 faceU(Direction face) {
        return switch (face) {
            case UP, DOWN, SOUTH -> new Vec3(1.0D, 0.0D, 0.0D);
            case NORTH -> new Vec3(-1.0D, 0.0D, 0.0D);
            case WEST -> new Vec3(0.0D, 0.0D, 1.0D);
            case EAST -> new Vec3(0.0D, 0.0D, -1.0D);
        };
    }

    private static Vec3 faceV(Direction face) {
        return switch (face) {
            case UP -> new Vec3(0.0D, 0.0D, -1.0D);
            case DOWN -> new Vec3(0.0D, 0.0D, 1.0D);
            case NORTH, SOUTH, WEST, EAST -> new Vec3(0.0D, 1.0D, 0.0D);
        };
    }

    private static void appendVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 camera,
                                     Vec3 point, Vec3 normal, int color) {
        vertices.addVertex(matrix,
                    (float) (point.x - camera.x),
                    (float) (point.y - camera.y),
                    (float) (point.z - camera.z))
            .setColor((color >>> 16) & 0xFF, (color >>> 8) & 0xFF, color & 0xFF, (color >>> 24) & 0xFF)
            .setUv(0.0F, 0.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal((float) normal.x, (float) normal.y, (float) normal.z);
    }

    private record Ray(Vec3 start, Vec3 end) {
    }
}
