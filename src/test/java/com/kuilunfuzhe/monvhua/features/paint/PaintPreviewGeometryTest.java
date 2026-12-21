package com.kuilunfuzhe.monvhua.features.paint;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PaintPreviewGeometryTest {
    private static final BlockPos POS = new BlockPos(-17, 223, 32);

    @Test
    void singlePixelCoversTheEntireCellOnAllSixFaces() {
        int size = PaintOverlayStore.SIZE;
        for (Direction face : Direction.values()) {
            List<Vec3> vertices = new ArrayList<>();
            PaintPreviewGeometry.pixel(POS, face, size - 1, 0, vertices::add);
            assertEquals(4, vertices.size());
            assertEquals(1.0 / (size * size), area(vertices, face), 1e-9);
            assertEquals(PaintSurface.point(POS, face, size, 1, 1.0 / size, 0.006), vertices.get(2));
        }
    }

    @Test
    void eraserJoinsAdjacentSectorsWithoutGapsOrOverdraw() {
        for (Direction face : Direction.values()) {
            for (double radius : new double[] {0.5, 4.5, 199.5}) {
                List<Vec3> vertices = new ArrayList<>();
                PaintPreviewGeometry.disk(POS, face, radius, vertices::add);
                assertEquals(32 * 4, vertices.size());
                assertEquals(32 * radius * radius * Math.sin(Math.PI / 32), area(vertices, face), 1e-8);
                for (int i = 0; i < vertices.size(); i += 4) {
                    assertEquals(vertices.get(i + 3), vertices.get((i + 5) % vertices.size()));
                    assertEquals(vertices.get(0), vertices.get(i));
                }
            }
        }
    }

    private static double area(List<Vec3> vertices, Direction face) {
        Vec3 normal = PaintSurface.normal(face);
        for (Vec3 vertex : vertices) {
            assertEquals(0.506, vertex.subtract(Vec3.atCenterOf(POS)).dot(normal), 1e-10);
        }
        double area = 0;
        for (int i = 0; i < vertices.size(); i += 4) {
            Vec3 origin = vertices.get(i);
            Vec3 diagonal = vertices.get(i + 2).subtract(origin);
            double a = vertices.get(i + 1).subtract(origin).cross(diagonal).dot(normal);
            double b = diagonal.cross(vertices.get(i + 3).subtract(origin)).dot(normal);
            assertTrue(a > 0 && b > 0, face.name());
            area += (a + b) / 2;
        }
        return area;
    }
}
