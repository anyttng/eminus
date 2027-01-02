package com.eminus.mesh.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.rig.ShapedModels;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class FaceRectTest {
    private static final CellFrame FRAME = new CellFrame(-64);
    private static final long FINE_CELL = CellKey.pack(DetailLevel.MIN, 13, 4, -12);
    private static final long COARSE_CELL = CellKey.pack(DetailLevel.MIN + 1, 1, 0, 0);
    private static final long DATA = Quad.data(0, 1, 0);
    private static final int DOWN = Direction.DOWN.get3DDataValue();
    private static final int UP = Direction.UP.get3DDataValue();
    private static final int SOUTH = Direction.SOUTH.get3DDataValue();
    private static final int WEST = Direction.WEST.get3DDataValue();
    private static final float[] NO_INSETS = new float[BakedModel.FACE_COUNT];
    private static final float[] CUBE = {0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F};
    private static final float[] SNOW_LAYER = {0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F};
    private static final float SNOW_TOP_INSET = 0.875F;
    private static final double EXACT = 1.0e-6;

    @Test
    void mergedWestFaceSpansItsVoxelsInBlocks() {
        FaceRect rect = rect(Quad.of(DATA, WEST, 9, 22, 10, 2, 1), QuadPlacement.NONE, FINE_CELL, NO_INSETS, CUBE, 0);

        assertEquals(Direction.Axis.X, rect.normal());
        assertEquals(425.0, rect.blockPlane(), EXACT);
        assertEquals(-374.0, rect.blockWidthFrom(), EXACT);
        assertEquals(-372.0, rect.blockWidthTo(), EXACT);
        assertEquals(86.0, rect.blockHeightFrom(), EXACT);
        assertEquals(87.0, rect.blockHeightTo(), EXACT);
        assertTrue(rect.isExact());
    }

    @Test
    void snowLayerTopSitsAtItsInset() {
        float[] insets = NO_INSETS.clone();
        insets[UP] = SNOW_TOP_INSET;

        FaceRect rect = rect(Quad.of(DATA, UP, 10, 21, 8, 1, 1), QuadPlacement.NONE, FINE_CELL, insets,
                SNOW_LAYER, 0);

        assertEquals(Direction.Axis.Y, rect.normal());
        assertEquals(85.125, rect.blockPlane(), EXACT);
        assertEquals(426.0, rect.blockWidthFrom(), EXACT);
        assertEquals(-376.0, rect.blockHeightFrom(), EXACT);
        assertEquals(-375.0, rect.blockHeightTo(), EXACT);
    }

    @Test
    void snowLayerSideIsAsTallAsTheLayer() {
        float[] insets = NO_INSETS.clone();
        insets[UP] = SNOW_TOP_INSET;

        FaceRect rect = rect(Quad.of(DATA, SOUTH, 10, 21, 7, 1, 1), QuadPlacement.NONE, FINE_CELL, insets,
                SNOW_LAYER, 0);

        assertEquals(Direction.Axis.Z, rect.normal());
        assertEquals(-376.0, rect.blockPlane(), EXACT);
        assertEquals(85.0, rect.blockHeightFrom(), EXACT);
        assertEquals(85.125, rect.blockHeightTo(), EXACT);
    }

    @Test
    void coarseSideStartsAboveItsLowGap() {
        int placement = 1 << VoxelEntry.LOW_GAP_SHIFT;

        FaceRect rect = rect(Quad.of(DATA, WEST, 3, 0, 5, 1, 2), placement, COARSE_CELL, NO_INSETS, CUBE, 0);

        assertEquals(70.0, rect.blockPlane(), EXACT);
        assertEquals(10.0, rect.blockWidthFrom(), EXACT);
        assertEquals(12.0, rect.blockWidthTo(), EXACT);
        assertEquals(-63.0, rect.blockHeightFrom(), EXACT);
        assertEquals(-60.0, rect.blockHeightTo(), EXACT);
    }

    @Test
    void fluidFaceIsItsVoxelRectAndInexact() {
        float[] insets = NO_INSETS.clone();
        insets[DOWN] = SNOW_TOP_INSET;

        FaceRect rect = rect(Quad.of(DATA, DOWN, 2, 3, 3, 3, 1), QuadPlacement.NONE, FINE_CELL, insets, CUBE,
                ModelMetadata.FLUID);

        assertEquals(67.0, rect.blockPlane(), EXACT);
        assertEquals(418.0, rect.blockWidthFrom(), EXACT);
        assertEquals(421.0, rect.blockWidthTo(), EXACT);
        assertFalse(rect.isExact());
    }

    @Test
    void bladeHasNoAxisRect() {
        long blade = Quad.of(DATA, Quad.bladeFace(0), 1, 1, 1, 1, 1);

        assertNull(FaceRect.of(blade, QuadPlacement.NONE, FINE_CELL, FRAME, ShapedModels.of(NO_INSETS, CUBE, 0)));
    }

    @Test
    void faceOpaqueAtEveryLevelIsSolid() {
        assertTrue(isWestSolid(FaceMask.ALL, 0));
        assertTrue(isWestSolid(FaceMask.ALL, ModelMetadata.FLUID));
    }

    @Test
    void faceWithHolesIsNotSolid() {
        assertFalse(isWestSolid(FaceMask.ALL & ~(1 << WEST), 0));
    }

    @Test
    void translucentOrMovedFaceIsNotSolid() {
        assertFalse(isWestSolid(FaceMask.ALL, ModelMetadata.FLUID | ModelMetadata.TRANSLUCENT));
        assertFalse(isWestSolid(FaceMask.ALL, ModelMetadata.MOVED));
    }

    private static boolean isWestSolid(int solidFaces, int metadata) {
        BakedModel model = ShapedModels.of(NO_INSETS, CUBE, metadata);
        FaceRect rect = FaceRect.of(Quad.of(DATA, WEST, 9, 22, 10, 1, 1), QuadPlacement.NONE, FINE_CELL, FRAME,
                model.withVariants(model.variants(), solidFaces));
        assertNotNull(rect);
        return rect.isSolid();
    }

    private static FaceRect rect(long quad, int placement, long key, float[] insets, float[] bounds, int metadata) {
        FaceRect rect = FaceRect.of(quad, placement, key, FRAME, ShapedModels.of(insets, bounds, metadata));
        assertNotNull(rect);
        return rect;
    }
}
