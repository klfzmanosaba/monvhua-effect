package com.kuilunfuzhe.monvhua.features.paint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaintSurfaceTest {
    private static final BlockPos ORIGIN = new BlockPos(10, 64, -20);

    @Test
    void draggingUpAndLeftMovesTheAnchorToTheAdjacentBlock() {
        assertEquals(new PaintSurface.MicroAnchor(new BlockPos(9, 65, -20), 9, 9),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, -55, -55));
    }

    @Test
    void localCoordinatesStayOnTheOriginalBlock() {
        assertEquals(new PaintSurface.MicroAnchor(ORIGIN, 23, 41),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, 23, 41));
        assertEquals(new PaintSurface.MicroAnchor(ORIGIN, 0, 63),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, 0, 63));
    }

    @Test
    void exactAndAdjacentBoundariesNormalizeToTheCorrectBlock() {
        assertEquals(new PaintSurface.MicroAnchor(new BlockPos(9, 65, -20), 0, 0),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, -64, -64));
        assertEquals(new PaintSurface.MicroAnchor(new BlockPos(9, 63, -20), 63, 0),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, -1, 64));
        assertEquals(new PaintSurface.MicroAnchor(new BlockPos(8, 64, -20), 63, 0),
                PaintSurface.normalizeAnchor(ORIGIN, Direction.SOUTH, -65, 0));
    }

    @Test
    void anchorMovesAlongTheWorldAxesOfEachFace() {
        assertFaceAnchor(Direction.UP, new BlockPos(11, 64, -23));
        assertFaceAnchor(Direction.DOWN, new BlockPos(11, 64, -17));
        assertFaceAnchor(Direction.NORTH, new BlockPos(9, 67, -20));
        assertFaceAnchor(Direction.SOUTH, new BlockPos(11, 67, -20));
        assertFaceAnchor(Direction.WEST, new BlockPos(10, 67, -19));
        assertFaceAnchor(Direction.EAST, new BlockPos(10, 67, -21));
    }

    private static void assertFaceAnchor(Direction face, BlockPos expectedPos) {
        assertEquals(new PaintSurface.MicroAnchor(expectedPos, 1, 63),
                PaintSurface.normalizeAnchor(ORIGIN, face, 65, -129), face.name());
    }
}
