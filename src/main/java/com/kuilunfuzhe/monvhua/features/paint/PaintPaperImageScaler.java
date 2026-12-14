package com.kuilunfuzhe.monvhua.features.paint;

final class PaintPaperImageScaler {
    private PaintPaperImageScaler() {
    }

    static ScaledImage scaleForPlacement(int[] source, int width, int height, int targetWidth, int targetHeight, int rotation) {
        // The target rectangle is expressed in world orientation. Keep the pixels unrotated for placement.
        boolean swapsAxes = (rotation & 1) != 0;
        int scaledWidth = swapsAxes ? targetHeight : targetWidth;
        int scaledHeight = swapsAxes ? targetWidth : targetHeight;
        if (scaledWidth == width && scaledHeight == height) {
            return new ScaledImage(width, height, source);
        }

        int[] scaled = new int[scaledWidth * scaledHeight];
        long destinationPixelArea = (long) width * height;
        // Integer coordinates in units of 1/scaledWidth and 1/scaledHeight preserve fractional pixel coverage.
        for (int y = 0; y < scaledHeight; y++) {
            long top = (long) y * height;
            long bottom = top + height;
            int firstRow = (int) (top / scaledHeight);
            int lastRow = (int) ((bottom - 1) / scaledHeight);
            for (int x = 0; x < scaledWidth; x++) {
                long left = (long) x * width;
                long right = left + width;
                int firstColumn = (int) (left / scaledWidth);
                int lastColumn = (int) ((right - 1) / scaledWidth);
                long alpha = 0;
                long red = 0;
                long green = 0;
                long blue = 0;
                for (int sourceY = firstRow; sourceY <= lastRow; sourceY++) {
                    long sourceTop = (long) sourceY * scaledHeight;
                    long overlapY = Math.min(bottom, sourceTop + scaledHeight) - Math.max(top, sourceTop);
                    for (int sourceX = firstColumn; sourceX <= lastColumn; sourceX++) {
                        int color = source[sourceY * width + sourceX];
                        int sourceAlpha = color >>> 24;
                        if (sourceAlpha == 0) {
                            continue;
                        }
                        long sourceLeft = (long) sourceX * scaledWidth;
                        long overlapX = Math.min(right, sourceLeft + scaledWidth) - Math.max(left, sourceLeft);
                        long weight = overlapX * overlapY * sourceAlpha;
                        alpha += weight;
                        red += weight * ((color >>> 16) & 0xFF);
                        green += weight * ((color >>> 8) & 0xFF);
                        blue += weight * (color & 0xFF);
                    }
                }
                int outputAlpha = divideRounded(alpha, destinationPixelArea);
                if (outputAlpha != 0) {
                    scaled[y * scaledWidth + x] = (outputAlpha << 24) | (divideRounded(red, alpha) << 16)
                            | (divideRounded(green, alpha) << 8) | divideRounded(blue, alpha);
                }
            }
        }
        return new ScaledImage(scaledWidth, scaledHeight, scaled);
    }

    private static int divideRounded(long numerator, long denominator) {
        return (int) ((numerator + denominator / 2) / denominator);
    }

    record ScaledImage(int width, int height, int[] pixels) {
    }
}
