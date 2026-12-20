package com.eminus.render.arena;

import com.eminus.cell.DetailLevel;
import com.eminus.settings.FarDistance;

public final class ArenaDemand {
    public static final int TERRAIN_BAND_BLOCKS = 224;
    public static final float PREFETCH_SHARE = 0.8F;

    private static final int SQUARE_SIDES = 4;

    private ArenaDemand() {
    }

    public static int cellsPerColumn(int level) {
        return Math.max(1, Math.ceilDiv(TERRAIN_BAND_BLOCKS, DetailLevel.blocksPerCell(level)));
    }

    public static double subdivisionRadiusBlocks(int level, float focalPixels, int subdivisionPixels) {
        return (double) DetailLevel.blocksPerCell(level) * focalPixels / subdivisionPixels;
    }

    public static int columnCount(int level, float focalPixels, int subdivisionPixels, int farRenderCells) {
        double farBlocks = (double) farRenderCells * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
        double sideBlocks = DetailLevel.blocksPerCell(level);
        if (level >= DetailLevel.MAX) {
            return (int) Math.round(Math.PI * farBlocks * farBlocks / (sideBlocks * sideBlocks));
        }

        double parentReachBlocks = Math.min(
                subdivisionRadiusBlocks(level + 1, focalPixels, subdivisionPixels) / PREFETCH_SHARE, farBlocks);
        return (int) Math.round(parentSquaresAreaBlocks(parentReachBlocks, DetailLevel.blocksPerCell(level + 1))
                / (sideBlocks * sideBlocks));
    }

    private static double parentSquaresAreaBlocks(double reachBlocks, double parentSideBlocks) {
        return Math.PI * reachBlocks * reachBlocks + SQUARE_SIDES * reachBlocks * parentSideBlocks
                + parentSideBlocks * parentSideBlocks;
    }

    public static int totalColumns(int lowestLevel, float focalPixels, int subdivisionPixels, int farRenderCells) {
        int total = 0;

        for (int level = Math.max(lowestLevel, DetailLevel.MIN); level <= DetailLevel.MAX; level++) {
            total += columnCount(level, focalPixels, subdivisionPixels, farRenderCells);
        }

        return total;
    }
}
