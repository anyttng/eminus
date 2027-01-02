package com.eminus.model.baked;

import com.eminus.model.port.MipBlend;
import com.eminus.model.port.MipStrategy;
import com.eminus.model.texel.Argb;
import com.eminus.model.texel.Mips;

public final class FaceMips {
    public static int[][] colorLevels(int[] face, int sideTexels, FaceMip mip, boolean isOpaque, MipBlend blend) {
        // A face is stored bottom-up; the game's float sums run over the sprite's rows top-down.
        flipRows(face, sideTexels);
        int[][] levels = chain(face, sideTexels, mip, blend);
        finish(levels, sideTexels, isOpaque);
        return levels;
    }

    private static int[][] chain(int[] face, int sideTexels, FaceMip mip, MipBlend blend) {
        boolean isCutout = mip.strategy() == MipStrategy.CUTOUT;
        Mips.Mean mean = (first, second, third, fourth) -> blend.blend(first, second, third, fourth, isCutout);

        int[][] levels = new int[Mips.levelCount(sideTexels)][];
        levels[0] = face;
        for (int level = 1; level < levels.length; level++) {
            levels[level] = Mips.halve(levels[level - 1], sideTexels >> (level - 1), mean);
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

    private FaceMips() {
    }
}
