package com.eminus.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CellTest {
    private static final long KEY = CellKey.pack(2, -3, 1, 7);
    private static final long STONE = VoxelEntry.pack(17, 4, VoxelEntry.light(0, 0));
    private static final long GRASS = VoxelEntry.pack(9, 4, VoxelEntry.light(15, 0));

    @Test
    void theGrandchildMaskCarriesEveryRegionHoldingAVoxel() {
        Cell cell = Cell.blank(KEY);
        assertEquals(OccupancyMask.NO_GRANDCHILDREN, cell.grandchildOccupancy());

        cell.trySet(1, 2, 3, STONE);
        cell.trySet(30, 17, 9, GRASS);

        assertEquals((1L << OccupancyMask.grandchildOf(1, 2, 3)) | (1L << OccupancyMask.grandchildOf(30, 17, 9)),
                cell.grandchildOccupancy());
    }

    @Test
    void aBlankCellIsAirUnderFullSkyLight() {
        Cell cell = Cell.blank(KEY);

        assertEquals(KEY, cell.getKey());
        assertTrue(cell.isEmpty());
        assertEquals(OccupancyMask.EMPTY, cell.getOccupancy());
        assertEquals(1, cell.getPaletteEntryCount());
        assertEquals(VoxelEntry.AIR, cell.get(0, 0, 0));
        assertEquals(VoxelEntry.AIR, cell.get(31, 31, 31));
        assertEquals(VoxelEntry.MAX_LIGHT, VoxelEntry.skyLight(cell.get(5, 6, 7)));
    }

    @Test
    void aWriteOfAnUnchangedValueReportsNoChange() {
        Cell cell = Cell.blank(KEY);

        assertTrue(cell.trySet(1, 2, 3, STONE));
        assertFalse(cell.trySet(1, 2, 3, STONE));
        assertFalse(cell.trySet(0, 0, 0, VoxelEntry.AIR));
    }

    @Test
    void thePaletteHoldsOneEntryPerDistinctValue() {
        Cell cell = Cell.blank(KEY);

        cell.trySet(1, 1, 1, STONE);
        cell.trySet(2, 2, 2, STONE);
        cell.trySet(3, 3, 3, GRASS);

        assertEquals(3, cell.getPaletteEntryCount());
        assertEquals(STONE, cell.get(2, 2, 2));
        assertEquals(GRASS, cell.get(3, 3, 3));
    }

    @Test
    void theMaskFollowsTheOctantOfEveryWrite() {
        Cell cell = Cell.blank(KEY);

        cell.trySet(20, 4, 20, STONE);

        assertFalse(cell.isEmpty());
        assertEquals(1 << OccupancyMask.octantOf(20, 4, 20), cell.getOccupancy());

        cell.trySet(20, 4, 20, VoxelEntry.AIR);

        assertTrue(cell.isEmpty());
    }

    @Test
    void anOctantStaysOccupiedUntilItsLastVoxelIsCleared() {
        Cell cell = Cell.blank(KEY);

        cell.trySet(1, 1, 1, STONE);
        cell.trySet(2, 2, 2, GRASS);
        cell.trySet(1, 1, 1, VoxelEntry.AIR);

        assertFalse(cell.isEmpty());

        cell.trySet(2, 2, 2, VoxelEntry.AIR);

        assertTrue(cell.isEmpty());
    }

    @Test
    void expandAndReadBackCarryEveryVoxel() {
        Cell cell = Cell.blank(KEY);
        long[] scratch = new long[DetailLevel.VOXELS_PER_CELL];
        cell.expand(scratch);

        assertFalse(cell.tryReadBack(scratch));

        for (int y = 0; y < DetailLevel.VOXELS_PER_SIDE / 2; y++) {
            for (int z = 0; z < DetailLevel.VOXELS_PER_SIDE; z++) {
                for (int x = 0; x < DetailLevel.VOXELS_PER_SIDE; x++) {
                    scratch[DetailLevel.voxelIndex(x, y, z)] = STONE;
                }
            }
        }

        assertTrue(cell.tryReadBack(scratch));
        assertEquals(STONE, cell.get(0, 15, 0));
        assertEquals(VoxelEntry.AIR, cell.get(0, 16, 0));
        assertEquals(2, cell.getPaletteEntryCount());
        assertEquals(0b1111, cell.getOccupancy());
    }

    @Test
    void aRestoredCellRecomputesItsMask() {
        long[] palette = {VoxelEntry.AIR, STONE};
        short[] indices = new short[DetailLevel.VOXELS_PER_CELL];
        indices[DetailLevel.voxelIndex(20, 20, 20)] = 1;

        Cell cell = Cell.of(KEY, palette, indices);

        assertEquals(STONE, cell.get(20, 20, 20));
        assertEquals(VoxelEntry.AIR, cell.get(0, 0, 0));
        assertEquals(1 << OccupancyMask.octantOf(20, 20, 20), cell.getOccupancy());
    }

    @Test
    void thePaletteSurvivesMoreDistinctWritesThanTheIndexWidth() {
        Cell cell = Cell.blank(KEY);
        int writeCount = 70_000;

        for (int state = 1; state <= writeCount; state++) {
            assertTrue(cell.trySet(0, 0, 0, VoxelEntry.pack(state, 0, 0)));
        }

        assertEquals(VoxelEntry.pack(writeCount, 0, 0), cell.get(0, 0, 0));
        assertTrue(cell.getPaletteEntryCount() <= DetailLevel.VOXELS_PER_CELL);
        assertEquals(1, cell.getOccupancy());
    }
}
