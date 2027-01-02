package com.eminus.model.baked;

import com.eminus.model.port.MipStrategy;
import com.eminus.model.texel.Argb;
import com.eminus.model.texel.Mips;
import com.eminus.model.texel.Solidify;

public final class FaceMips {
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int DARK_NUMERATOR = 3;
    private static final int DARK_DENOMINATOR = 4;
    private static final int UNDRAWN_DARKEST = -1;
    private static final float CUTOUT_REFERENCE = 0.5F;
    private static final float STRICT_CUTOUT_REFERENCE = 0.3F;
    private static final int SUBSAMPLE_COUNT = 4;
    private static final float SUBSAMPLE_CELLS = SUBSAMPLE_COUNT * SUBSAMPLE_COUNT;
    private static final float SUBSAMPLE_CENTER = 0.5F;
    private static final int SCALE_STEP_COUNT = 5;
    private static final float MAX_ALPHA_SCALE = 4.0F;
    private static final float ALPHA_LIFT = 0.025F;

    public static int[][] colorLevels(int[] face, int sideTexels, FaceMip mip, boolean isOpaque) {
        // A face is stored bottom-up; the game's float sums run over the sprite's rows top-down.
        flipRows(face, sideTexels);
        fillEmpty(face, sideTexels, mip.strategy());
        int[][] levels = chain(face, sideTexels, mip);
        finish(levels, sideTexels, isOpaque);
        return levels;
    }

    private static void fillEmpty(int[] face, int sideTexels, MipStrategy strategy) {
        switch (strategy) {
            case CUTOUT, STRICT_CUTOUT -> Solidify.apply(face, sideTexels, sideTexels);
            case DARK_CUTOUT -> fillEmptyDark(face, sideTexels);
            case MEAN -> { }
        }
    }

    private static int[][] chain(int[] face, int sideTexels, FaceMip mip) {
        MipStrategy strategy = mip.strategy();
        boolean isCutout = strategy != MipStrategy.MEAN;
        float reference = strategy == MipStrategy.STRICT_CUTOUT ? STRICT_CUTOUT_REFERENCE : CUTOUT_REFERENCE;
        float coverage = isCutout ? coverage(face, sideTexels, reference, 1.0F) : 0.0F;
        Mips.Mean mean = strategy == MipStrategy.DARK_CUTOUT ? Argb::darkenedAlphaBlend : Argb::meanLinear;

        int[][] levels = new int[Mips.levelCount(sideTexels)][];
        levels[0] = face;
        for (int level = 1; level < levels.length; level++) {
            levels[level] = Mips.halve(levels[level - 1], sideTexels >> (level - 1), mean);
            if (isCutout) {
                scaleAlphaToCoverage(levels[level], sideTexels >> level, coverage, reference, mip.alphaCutoffBias());
            }
        }

        return levels;
    }

    private static void finish(int[][] levels, int sideTexels, boolean isOpaque) {
        for (int level = 0; level < levels.length; level++) {
            flipRows(levels[level], sideTexels >> level);
            if (isOpaque) {
                for (int texel = 0; texel < levels[level].length; texel++) {
                    levels[level][texel] = Argb.opaque(levels[level][texel]);
                }
            }
        }
    }

    private static void flipRows(int[] texels, int sideTexels) {
        for (int top = 0, bottom = sideTexels - 1; top < bottom; top++, bottom--) {
            for (int x = 0; x < sideTexels; x++) {
                int swapped = texels[top * sideTexels + x];
                texels[top * sideTexels + x] = texels[bottom * sideTexels + x];
                texels[bottom * sideTexels + x] = swapped;
            }
        }
    }

    private static void fillEmptyDark(int[] face, int sideTexels) {
        int darkest = darkest(face, sideTexels);
        int dark = darkened(darkest, RED_SHIFT) << RED_SHIFT | darkened(darkest, GREEN_SHIFT) << GREEN_SHIFT
                | darkened(darkest, 0);
        for (int texel = 0; texel < face.length; texel++) {
            if ((face[texel] & ALPHA_MASK) == 0) {
                face[texel] = dark;
            }
        }
    }

    private static int darkest(int[] face, int sideTexels) {
        int darkest = UNDRAWN_DARKEST;
        int minBrightness = Integer.MAX_VALUE;

        for (int column = 0; column < sideTexels; column++) {
            for (int texel = column; texel < face.length; texel += sideTexels) {
                int argb = face[texel];
                if ((argb & ALPHA_MASK) != 0 && brightness(argb) < minBrightness) {
                    minBrightness = brightness(argb);
                    darkest = argb;
                }
            }
        }

        return darkest;
    }

    private static int brightness(int argb) {
        return (argb >>> RED_SHIFT & CHANNEL_MASK) + (argb >>> GREEN_SHIFT & CHANNEL_MASK) + (argb & CHANNEL_MASK);
    }

    private static int darkened(int argb, int shift) {
        return DARK_NUMERATOR * (argb >>> shift & CHANNEL_MASK) / DARK_DENOMINATOR;
    }

    private static float coverage(int[] level, int sideTexels, float reference, float scale) {
        float coverage = 0.0F;

        for (int y = 0; y < sideTexels - 1; y++) {
            for (int x = 0; x < sideTexels - 1; x++) {
                float alpha00 = scaled(level[y * sideTexels + x], scale);
                float alpha10 = scaled(level[y * sideTexels + x + 1], scale);
                float alpha01 = scaled(level[(y + 1) * sideTexels + x], scale);
                float alpha11 = scaled(level[(y + 1) * sideTexels + x + 1], scale);
                coverage += coveredSubsampleCount(alpha00, alpha10, alpha01, alpha11, reference) / SUBSAMPLE_CELLS;
            }
        }

        return coverage / ((sideTexels - 1) * (sideTexels - 1));
    }

    private static int coveredSubsampleCount(float alpha00, float alpha10, float alpha01, float alpha11,
            float reference) {
        int covered = 0;
        for (int subsampleY = 0; subsampleY < SUBSAMPLE_COUNT; subsampleY++) {
            float fy = (subsampleY + SUBSAMPLE_CENTER) / SUBSAMPLE_COUNT;
            for (int subsampleX = 0; subsampleX < SUBSAMPLE_COUNT; subsampleX++) {
                float fx = (subsampleX + SUBSAMPLE_CENTER) / SUBSAMPLE_COUNT;
                float alpha = alpha00 * (1.0F - fx) * (1.0F - fy) + alpha10 * fx * (1.0F - fy)
                        + alpha01 * (1.0F - fx) * fy + alpha11 * fx * fy;
                if (alpha > reference) {
                    covered++;
                }
            }
        }

        return covered;
    }

    private static float scaled(int argb, float scale) {
        return Math.clamp(Argb.alphaFloat(argb) * scale, 0.0F, 1.0F);
    }

    private static void scaleAlphaToCoverage(int[] level, int sideTexels, float desired, float reference, float bias) {
        float scale = coverageScale(level, sideTexels, desired, reference);
        for (int texel = 0; texel < level.length; texel++) {
            float alpha = Argb.alphaFloat(level[texel]) * scale + bias + ALPHA_LIFT;
            level[texel] = Argb.withAlpha(Math.clamp(alpha, 0.0F, 1.0F), level[texel]);
        }
    }

    private static float coverageScale(int[] level, int sideTexels, float desired, float reference) {
        float minScale = 0.0F;
        float maxScale = MAX_ALPHA_SCALE;
        float scale = 1.0F;
        float bestScale = 1.0F;
        float bestError = Float.MAX_VALUE;

        for (int step = 0; step < SCALE_STEP_COUNT; step++) {
            float current = coverage(level, sideTexels, reference, scale);
            float error = Math.abs(current - desired);
            if (error < bestError) {
                bestError = error;
                bestScale = scale;
            }

            if (current < desired) {
                minScale = scale;
            } else {
                if (!(current > desired)) {
                    break;
                }

                maxScale = scale;
            }

            scale = (minScale + maxScale) * 0.5F;
        }

        return bestScale;
    }

    private FaceMips() {
    }
}
