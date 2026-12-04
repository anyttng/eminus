package com.eminus.render.arena;

import com.eminus.cell.DetailLevel;
import com.eminus.settings.FarDistance;

public final class ArenaDemand {
    public static final int TERRAIN_BAND_BLOCKS = 96;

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
        double reachBlocks = level >= DetailLevel.MAX
                ? farBlocks
                : Math.min(2.0 * subdivisionRadiusBlocks(level, focalPixels, subdivisionPixels), farBlocks);
        double sideBlocks = DetailLevel.blocksPerCell(level);

        return (int) Math.round(Math.PI * reachBlocks * reachBlocks / (sideBlocks * sideBlocks));
    }

    public static int totalColumns(int lowestLevel, float focalPixels, int subdivisionPixels, int farRenderCells) {
        int total = 0;

        for (int level = Math.max(lowestLevel, DetailLevel.MIN); level <= DetailLevel.MAX; level++) {
            total += columnCount(level, focalPixels, subdivisionPixels, farRenderCells);
        }

        return total;
    }
}
