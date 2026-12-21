package com.kuilunfuzhe.monvhua.features.paint;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Preview vertices use the same face coordinates and QUADS topology as the painted surface. */
final class PaintPreviewGeometry {
    private static final double PIXEL = 1.0D / PaintOverlayStore.SIZE;
    private static final double OFFSET = 0.006D;
    private static final int SEGMENTS = 64;

    private PaintPreviewGeometry() {}

    static void pixel(BlockPos pos, Direction face, int x, int y, Consumer<Vec3> vertex) {
        vertex.accept(PaintSurface.point(pos, face, x, y, PIXEL, OFFSET));
        vertex.accept(PaintSurface.point(pos, face, x, y + 1, PIXEL, OFFSET));
        vertex.accept(PaintSurface.point(pos, face, x + 1, y + 1, PIXEL, OFFSET));
        vertex.accept(PaintSurface.point(pos, face, x + 1, y, PIXEL, OFFSET));
    }

    static void disk(BlockPos pos, Direction face, double radius, Consumer<Vec3> vertex) {
        Vec3 center = Vec3.atCenterOf(pos).add(PaintSurface.normal(face).scale(0.5D + OFFSET));
        Vec3 origin = PaintSurface.point(pos, face, 0, 0, 1, 0);
        Vec3 right = PaintSurface.point(pos, face, 1, 0, 1, 0).subtract(origin).scale(radius);
        Vec3 up = origin.subtract(PaintSurface.point(pos, face, 0, 1, 1, 0)).scale(radius);
        // A quad splits along its first-to-third diagonal, giving two adjacent sectors.
        Vec3 first = center.add(right);
        Vec3 previous = first;
        for (int i = 1; i <= SEGMENTS; i++) {
            double angle = Math.PI * 2 * i / SEGMENTS;
            Vec3 next = i == SEGMENTS ? first : center.add(right.scale(Math.cos(angle))).add(up.scale(Math.sin(angle)));
            if ((i & 1) != 0) {
                vertex.accept(center);
                vertex.accept(previous);
            }
            vertex.accept(next);
            previous = next;
        }
    }
}
