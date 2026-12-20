package com.eminus.render.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.DetailLevel;
import com.eminus.settings.FarDistance;
import com.eminus.settings.Settings;

import org.junit.jupiter.api.Test;

class ArenaDemandTest {
    private static final float FOCAL_PIXELS = 978.0F;
    private static final int FAR_CELLS = Settings.DEFAULT_FAR_RENDER_CELLS;
    private static final int SUBDIVISION = Settings.DEFAULT_DETAIL_DISTANCE.getSubdivisionPixels();
    private static final int NEAREST_RING = 1;
    private static final int PERCENT = 100;
    private static final int TOLERANCE_PERCENT = 2;
    private static final int CHILDREN_PER_PARENT_COLUMN = 4;
    private static final double CAMERA_X_SHARE = 0.3;
    private static final double CAMERA_Z_SHARE = 0.7;

    @Test
    void everyLevelTheFarDistanceLeavesWholeReachesAsFarInItsOwnCells() {
        int first = ArenaDemand.columnCount(DetailLevel.MIN, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);

        for (int level = DetailLevel.MIN + 1; level < DetailLevel.MAX - 1; level++) {
            assertEquals(first, ArenaDemand.columnCount(level, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS),
                    "Level " + level + " covers as many of its own columns as level " + DetailLevel.MIN);
        }
    }

    @Test
    void theColumnsAreTheChildrenOfEveryParentTheWalkRefines() {
        double farBlocks = (double) FAR_CELLS * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;

        for (int level = DetailLevel.MIN; level < DetailLevel.MAX; level++) {
            int parentSideBlocks = DetailLevel.blocksPerCell(level + 1);
            double refinedWithinBlocks = Math.min(
                    parentSideBlocks * FOCAL_PIXELS / (SUBDIVISION * ArenaDemand.PREFETCH_SHARE), farBlocks);
            long counted = (long) CHILDREN_PER_PARENT_COLUMN * parentsWithin(refinedWithinBlocks, parentSideBlocks);

            int columnCount = ArenaDemand.columnCount(level, FOCAL_PIXELS, SUBDIVISION, FAR_CELLS);
            assertTrue(Math.abs(columnCount - counted) <= counted * TOLERANCE_PERCENT / PERCENT,
                    "Level " + level + ": the walk refines parents holding " + counted
                            + " child columns, the formula answers " + columnCount);
        }
    }

    private static int parentsWithin(double reachBlocks, int sideBlocks) {
        double cameraX = CAMERA_X_SHARE * sideBlocks;
        double cameraZ = CAMERA_Z_SHARE * sideBlocks;
        int spanCells = (int) Math.ceil(reachBlocks / sideBlocks) + 1;
        int counted = 0;

        for (int x = -spanCells; x <= spanCells; x++) {
            for (int z = -spanCells; z <= spanCells; z++) {
                double dx = axisDistance(cameraX, x * sideBlocks, (x + 1) * sideBlocks);
                double dz = axisDistance(cameraZ, z * sideBlocks, (z + 1) * sideBlocks);
                if (dx * dx + dz * dz <= reachBlocks * reachBlocks) {
                    counted++;
                }
            }
        }

        return counted;
    }

    private static double axisDistance(double at, double min, double max) {
        return at < min ? min - at : Math.max(0.0, at - max);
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
