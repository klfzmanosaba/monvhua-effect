package com.kuilunfuzhe.monvhua.features.paint;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PaintPaperImageScalerTest {
    private static final int RED = 0xFFFF0000;
    private static final int BLUE = 0xFF0000FF;
    private static final int PURPLE = 0xFF800080;

    @Test
    void downscalingAlternatingColumnsKeepsBothColors() {
        int[] source = new int[128 * 128];
        for (int i = 0; i < source.length; i += 2) {
            source[i] = RED;
            source[i + 1] = BLUE;
        }
        int[] expected = new int[64 * 64];
        Arrays.fill(expected, PURPLE);

        var scaled = PaintPaperImageScaler.scaleForPlacement(source, 128, 128, 64, 64, 0);
        assertArrayEquals(expected, scaled.pixels());
    }

    @Test
    void weightsFractionalPixelCoverage() {
        var scaled = PaintPaperImageScaler.scaleForPlacement(new int[]{RED, BLUE, RED}, 3, 1, 2, 1, 0);
        assertArrayEquals(new int[]{0xFFAA0055, 0xFFAA0055}, scaled.pixels());
    }

    @Test
    void weightsCoverageByAlphaAndIgnoresHiddenColor() {
        var scaled = PaintPaperImageScaler.scaleForPlacement(new int[]{0x0000FF00, 0x80FF0000, BLUE}, 3, 1, 1, 1, 0);
        assertArrayEquals(new int[]{0x805500AA}, scaled.pixels());

        var transparent = PaintPaperImageScaler.scaleForPlacement(new int[]{0x0000FF00, 0x00FF0000}, 2, 1, 1, 1, 0);
        assertArrayEquals(new int[]{0}, transparent.pixels());
    }

    @Test
    void swapsTargetAxesForQuarterTurnsBeforePlacementRotatesTheImage() {
        int[] source = {RED, BLUE, RED, BLUE, 0xFFFFFFFF, 0xFF00FF00, 0xFFFFFFFF, 0xFF00FF00};
        for (int rotation : new int[]{1, 3}) {
            var scaled = PaintPaperImageScaler.scaleForPlacement(source, 4, 2, 2, 1, rotation);
            assertEquals(1, scaled.width());
            assertEquals(2, scaled.height());
            assertArrayEquals(new int[]{PURPLE, 0xFF80FF80}, scaled.pixels());
        }
    }

    @Test
    void keepsTheOriginalPixelsWhenTheRotatedDimensionsMatch() {
        int[] source = {RED, 0x80FF0000, BLUE, 0x0000FF00, 0xFFFFFFFF, 0};
        var scaled = PaintPaperImageScaler.scaleForPlacement(source, 3, 2, 2, 3, 1);
        assertEquals(3, scaled.width());
        assertEquals(2, scaled.height());
        assertSame(source, scaled.pixels());
    }

    @Test
    void scaleCoordinatesAndColorSumsDoNotOverflowForWideImages() {
        int[] source = new int[70_000];
        Arrays.fill(source, RED);
        var almostFullWidth = PaintPaperImageScaler.scaleForPlacement(source, source.length, 1, source.length - 1, 1, 0);
        int[] expected = new int[source.length - 1];
        Arrays.fill(expected, RED);
        assertArrayEquals(expected, almostFullWidth.pixels());

        var onePixel = PaintPaperImageScaler.scaleForPlacement(source, source.length, 1, 1, 1, 0);
        assertArrayEquals(new int[]{RED}, onePixel.pixels());
    }
}
