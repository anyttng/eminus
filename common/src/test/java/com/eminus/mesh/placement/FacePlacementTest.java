package com.eminus.mesh.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.rig.ShapedModels;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class FacePlacementTest {
    private static final int BLOCK = 1;
    private static final int COARSE_BLOCKS = 4;
    private static final int FINEST_LEVEL = 0;
    private static final int COARSE_LEVEL = 2;
    private static final int UP = Direction.UP.get3DDataValue();
    private static final int NORTH = Direction.NORTH.get3DDataValue();
    @SuppressWarnings("EnumOrdinal")
    private static final int Y = Direction.Axis.Y.ordinal();
    private static final long DATA = Quad.data(0, 1, 0);
    private static final int SOLID = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0);
    private static final float SLOPED_TOP_INSET = 0.5F;
    private static final float SLOPE_ALONG_WIDTH = 0.25F;
    private static final float STILL_WATER_TOP = 0.875F;
    private static final float STILL_WATER_STEPS = 223.0F;
    private static final float TOLERANCE = 1.0E-5F;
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

    @Test
    void aSlopedTopLeansAlongItsWidth() {
        float[] insets = ShapedModels.createInsets();
        insets[UP] = SLOPED_TOP_INSET;
        float[] slopes = ShapedModels.createSlopes();
        slopes[BakedModel.slopeIndex(UP)] = SLOPE_ALONG_WIDTH;
        BakedModel model = ShapedModels.of(insets, slopes, BakedModel.fullBounds(), SOLID);
        long quad = Quad.of(DATA, UP, 2, 3, 4, 1, 1);

        float[] start = FacePlacement.corner(quad, FINEST_LEVEL, QuadPlacement.NONE, model, FacePlacement.UNIT_START,
                FacePlacement.UNIT_START);
        float[] end = FacePlacement.corner(quad, FINEST_LEVEL, QuadPlacement.NONE, model, FacePlacement.UNIT_END,
                FacePlacement.UNIT_START);

        assertEquals(3.5F, start[Y], TOLERANCE);
        assertEquals(3.25F, end[Y], TOLERANCE);
    }

    @Test
    void aGappedFlatWaterSideEndsUnderItsHighGapAtItsOwnHeight() {
        float[] bounds = BakedModel.fullBounds();
        bounds[BakedModel.MAX_Y] = STILL_WATER_TOP;
        BakedModel model = ShapedModels.of(ShapedModels.createInsets(), bounds, ModelMetadata.FLUID);
        long quad = Quad.of(DATA, NORTH, 2, 5, 4, 1, 1);
        int placement = HIGH_GAP_BLOCKS << VoxelEntry.HIGH_GAP_SHIFT;

        float[] top = FacePlacement.corner(quad, COARSE_LEVEL, placement, model, FacePlacement.UNIT_START,
                FacePlacement.UNIT_END);

        assertEquals(5 + (1 + STILL_WATER_STEPS / FluidCorners.STEPS) / COARSE_BLOCKS, top[Y], TOLERANCE);
    }
}
