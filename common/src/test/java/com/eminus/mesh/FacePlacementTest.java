package com.eminus.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class FacePlacementTest {
    private static final int BLOCK = 1;
    private static final int COARSE_BLOCKS = 4;
    private static final int NO_GAP_BLOCKS = 0;
    private static final int LOW_GAP_BLOCKS = 1;
    private static final int HIGH_GAP_BLOCKS = 2;
    private static final float INSET_VOXELS = 0.25F;
    private static final boolean IS_INWARD = true;
    private static final boolean IS_OUTWARD = false;

    @Test
    void lowIsTheModelHeightAtBlockScale() {
        assertEquals(0.5F, FacePlacement.low(0.5F, NO_GAP_BLOCKS, BLOCK));
        assertEquals(0.125F, FacePlacement.low(0.5F, NO_GAP_BLOCKS, COARSE_BLOCKS));
    }

    @Test
    void lowStandsOnTheLowGap() {
        assertEquals(0.25F, FacePlacement.low(FacePlacement.FLOOR, LOW_GAP_BLOCKS, COARSE_BLOCKS));
        assertEquals(0.3125F, FacePlacement.low(0.25F, LOW_GAP_BLOCKS, COARSE_BLOCKS));
    }

    @Test
    void highIsTheModelHeightInTheTopBlock() {
        assertEquals(0.5F, FacePlacement.high(0.5F, NO_GAP_BLOCKS, BLOCK));
        assertEquals(0.875F, FacePlacement.high(0.5F, NO_GAP_BLOCKS, COARSE_BLOCKS));
    }

    @Test
    void highStandsUnderTheHighGap() {
        assertEquals(0.5F, FacePlacement.high(FacePlacement.CEILING, HIGH_GAP_BLOCKS, COARSE_BLOCKS));
        assertEquals(0.4375F, FacePlacement.high(0.75F, HIGH_GAP_BLOCKS, COARSE_BLOCKS));
    }

    @Test
    void aDownFaceTakesLowOfItsInset() {
        assertEquals(0.3125F, FacePlacement.depthVoxels(Direction.DOWN, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_OUTWARD));
        assertEquals(0.3125F, FacePlacement.depthVoxels(Direction.DOWN, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_INWARD));
    }

    @Test
    void anUpFaceTakesHighOfTheCeilingLessItsInset() {
        assertEquals(0.4375F, FacePlacement.depthVoxels(Direction.UP, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_OUTWARD));
        assertEquals(0.4375F, FacePlacement.depthVoxels(Direction.UP, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_INWARD));
    }

    @Test
    void aSideFaceTakesItsInsetFromItsOwnSideWhateverTheGaps() {
        assertEquals(0.25F, FacePlacement.depthVoxels(Direction.NORTH, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_OUTWARD));
        assertEquals(0.25F, FacePlacement.depthVoxels(Direction.WEST, INSET_VOXELS, NO_GAP_BLOCKS, NO_GAP_BLOCKS, BLOCK, IS_OUTWARD));
        assertEquals(0.75F, FacePlacement.depthVoxels(Direction.SOUTH, INSET_VOXELS, LOW_GAP_BLOCKS, HIGH_GAP_BLOCKS, COARSE_BLOCKS, IS_OUTWARD));
        assertEquals(0.75F, FacePlacement.depthVoxels(Direction.EAST, INSET_VOXELS, NO_GAP_BLOCKS, NO_GAP_BLOCKS, BLOCK, IS_OUTWARD));
    }

    @Test
    void anInwardSideFaceFlipsToTheOppositeSide() {
        assertEquals(0.75F, FacePlacement.depthVoxels(Direction.NORTH, INSET_VOXELS, NO_GAP_BLOCKS, NO_GAP_BLOCKS, BLOCK, IS_INWARD));
        assertEquals(0.25F, FacePlacement.depthVoxels(Direction.SOUTH, INSET_VOXELS, NO_GAP_BLOCKS, NO_GAP_BLOCKS, BLOCK, IS_INWARD));
    }
}
