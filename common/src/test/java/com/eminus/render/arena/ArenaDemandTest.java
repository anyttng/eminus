package com.eminus.render.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.DetailLevel;
import com.eminus.settings.Settings;

import org.junit.jupiter.api.Test;

class ArenaDemandTest {
    private static final float FOCAL_PIXELS = 978.0F;
    private static final int FAR_CELLS = Settings.DEFAULT_FAR_RENDER_CELLS;
    private static final int SUBDIVISION = Settings.DEFAULT_DETAIL_DISTANCE.getSubdivisionPixels();
    private static final int NEAREST_RING = 1;
    private static final int PERCENT = 100;

    @Test
    void everyLevelBelowTheTopReachesAsFarInItsOwnCells() {
        int first = ArenaDemand.columnCount(DetailLevel.MIN, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);

        for (int level = DetailLevel.MIN + 1; level < DetailLevel.MAX; level++) {
            assertEquals(first, ArenaDemand.columnCount(level, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS),
                    "Level " + level + " covers as many of its own columns as level " + DetailLevel.MIN);
        }
    }

    @Test
    void theColumnsAreTheCellsWhoseCenterLiesInsideTheReach() {
        int level = DetailLevel.MIN;
        double reachBlocks = 2.0 * ArenaDemand.subdivisionRadiusBlocks(level, FOCAL_PIXELS, SUBDIVISION);
        int sideBlocks = DetailLevel.blocksPerCell(level);
        int spanCells = (int) Math.ceil(reachBlocks / sideBlocks);
        int counted = 0;

        for (int x = -spanCells; x <= spanCells; x++) {
            for (int z = -spanCells; z <= spanCells; z++) {
                double centerX = (x + 0.5) * sideBlocks;
                double centerZ = (z + 0.5) * sideBlocks;

                if (centerX * centerX + centerZ * centerZ <= reachBlocks * reachBlocks) {
                    counted++;
                }
            }
        }

        int columnCount = ArenaDemand.columnCount(level, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);
        assertTrue(Math.abs(columnCount - counted) <= counted / PERCENT,
                "Counted " + counted + " cells inside the reach, the formula answers " + columnCount);
    }

    @Test
    void theTopLevelCoversTheDiscOfRootsTheRingBuilds() {
        int counted = 0;

        for (int x = -FAR_CELLS; x <= FAR_CELLS; x++) {
            for (int z = -FAR_CELLS; z <= FAR_CELLS; z++) {
                if (x * x + z * z <= FAR_CELLS * FAR_CELLS) {
                    counted++;
                }
            }
        }

        int columnCount = ArenaDemand.columnCount(DetailLevel.MAX, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);
        assertTrue(Math.abs(columnCount - counted) <= counted / (PERCENT / 5),
                "The disc holds " + counted + " root columns, the formula answers " + columnCount);
    }

    @Test
    void aFarDistanceShorterThanTheReachClipsTheCoarserLevelsHardest() {
        int fine = ArenaDemand.columnCount(DetailLevel.MIN, FOCAL_PIXELS, SUBDIVISION, NEAREST_RING);
        int coarse = ArenaDemand.columnCount(DetailLevel.MAX - 1, FOCAL_PIXELS, SUBDIVISION, NEAREST_RING);

        assertTrue(fine > coarse, "Clipped at the same radius, " + fine
                + " level-0 columns stand against " + coarse + " level-3 ones");
    }

    @Test
    void theTotalCountsEveryLevelFromTheLowestStoredOne() {
        int whole = ArenaDemand.totalColumns(DetailLevel.MIN, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);
        int withoutTheFinest = ArenaDemand.totalColumns(DetailLevel.MIN + 1, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);

        assertEquals(ArenaDemand.columnCount(DetailLevel.MIN, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS),
                whole - withoutTheFinest);
    }
}
