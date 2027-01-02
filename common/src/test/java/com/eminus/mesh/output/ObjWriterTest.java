package com.eminus.mesh.output;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.eminus.cell.CellKey;
import com.eminus.cell.FaceMask;
import com.eminus.cell.OccupancyMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.mesh.placement.QuadPlacement;
import com.eminus.mesh.quad.OcclusionWord;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.mesh.rig.ShapedModels;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.ModelSource;
import com.eminus.model.baked.AtlasFaces;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ObjWriterTest {
    private static final int STONE = 1;
    private static final int WATER = 2;
    private static final int SNOW = 3;
    private static final int SLAB = 4;
    private static final int PANE = 5;
    private static final int GRASS = 6;
    private static final int STILL_WATER = 7;
    private static final int COARSE_LEVEL = 2;
    private static final int SNOW_LEVEL = 1;
    private static final int FINEST_LEVEL = 0;
    private static final int UP = Direction.UP.get3DDataValue();
    private static final int NORTH = Direction.NORTH.get3DDataValue();
    private static final int WEST = Direction.WEST.get3DDataValue();
    private static final int EAST = Direction.EAST.get3DDataValue();
    private static final int FIRST_BLADE = Quad.bladeFace(0);
    private static final int LOW_GAP_BLOCKS = 1;
    private static final int HIGH_GAP_BLOCKS = 2;
    private static final int GAPS = HIGH_GAP_BLOCKS << VoxelEntry.HIGH_GAP_SHIFT | LOW_GAP_BLOCKS << VoxelEntry.LOW_GAP_SHIFT;
    private static final int NORTH_WEST = 204;
    private static final int NORTH_EAST = 102;
    private static final int SOUTH_WEST = 51;
    private static final int SOUTH_EAST = 153;
    private static final int CORNERS = NORTH_WEST << FluidCorners.NORTH_WEST_SHIFT
            | NORTH_EAST << FluidCorners.NORTH_EAST_SHIFT | SOUTH_WEST << FluidCorners.SOUTH_WEST_SHIFT
            | SOUTH_EAST << FluidCorners.SOUTH_EAST_SHIFT;
    private static final int SOLID = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0);
    private static final int WATER_METADATA = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0,
            ModelMetadata.FLUID | ModelMetadata.TRANSLUCENT);
    private static final float SNOW_TOP = 0.125F;
    private static final float SLAB_TOP = 0.5F;
    private static final float PANE_FROM = 0.4375F;
    private static final float PANE_TO = 0.5625F;
    private static final float BLADE_FROM = 0.25F;
    private static final float BLADE_TO = 0.75F;
    private static final float BLADE_TOP = 0.5F;
    private static final float STILL_WATER_TOP = 0.875F;
    private static final float STILL_WATER_STEPS = 223.0F;
    private static final float TOLERANCE = 1.0E-5F;

    private static final ModelSource SOURCE = source(Map.of(
            STONE, ShapedModels.of(ShapedModels.createInsets(), BakedModel.fullBounds(), SOLID),
            WATER, ShapedModels.of(ShapedModels.createInsets(), BakedModel.fullBounds(), WATER_METADATA),
            SNOW, ShapedModels.of(topInsets(SNOW_TOP), topBounds(SNOW_TOP), SOLID),
            SLAB, ShapedModels.of(topInsets(SLAB_TOP), topBounds(SLAB_TOP), SOLID),
            PANE, ShapedModels.of(paneInsets(), new float[] {PANE_FROM, 0, 0, PANE_TO, 1, 1}, SOLID),
            GRASS, ShapedModels.of(ShapedModels.createInsets(),
                    new float[] {BLADE_FROM, 0, BLADE_FROM, BLADE_TO, BLADE_TOP, BLADE_TO}, ModelMetadata.BLADED),
            STILL_WATER, ShapedModels.of(ShapedModels.createInsets(), topBounds(STILL_WATER_TOP), WATER_METADATA)));

    @TempDir
    Path folder;

    @Test
    void aGappedCoarseUpFaceSitsUnderItsHighGap() throws IOException {
        List<float[]> corners = written(COARSE_LEVEL, UP, STONE, GAPS, 3, 5, 7);

        assertCorners(corners, new float[][] {{3, 5.5F, 7}, {4, 5.5F, 7}, {4, 5.5F, 8}, {3, 5.5F, 8}});
    }

    @Test
    void aGappedCoarseSideFaceSpansOnlyTheOccupiedBlocks() throws IOException {
        List<float[]> corners = written(COARSE_LEVEL, NORTH, STONE, GAPS, 3, 5, 7);

        assertCorners(corners, new float[][] {{3, 5.25F, 7}, {4, 5.25F, 7}, {4, 5.5F, 7}, {3, 5.5F, 7}});
    }

    @Test
    void aSlopedWaterTopTakesEachCornerHeight() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, UP, WATER, CORNERS, 4, 6, 8);

        assertCorners(corners, new float[][] {
            {4, 6 + heightVoxels(NORTH_WEST), 8}, {5, 6 + heightVoxels(NORTH_EAST), 8}, {5, 6 + heightVoxels(SOUTH_EAST), 9},
            {4, 6 + heightVoxels(SOUTH_WEST), 9}});
    }

    @Test
    void aSlopedWaterSideEndsOnItsTwoCorners() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, NORTH, WATER, CORNERS, 4, 6, 8);

        assertCorners(corners, new float[][] {
            {4, 6, 8}, {5, 6, 8}, {5, 6 + heightVoxels(NORTH_EAST), 8}, {4, 6 + heightVoxels(NORTH_WEST), 8}});
    }

    @Test
    void aCoarseSnowLayerTopSitsAtItsLayerHeight() throws IOException {
        List<float[]> corners = written(SNOW_LEVEL, UP, SNOW, QuadPlacement.NONE, 3, 5, 7);

        assertCorners(corners, new float[][] {{3, 5.5625F, 7}, {4, 5.5625F, 7}, {4, 5.5625F, 8}, {3, 5.5625F, 8}});
    }

    @Test
    void aSlabTopSitsAtItsHalf() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, UP, SLAB, QuadPlacement.NONE, 4, 6, 8);

        assertCorners(corners, new float[][] {{4, 6.5F, 8}, {5, 6.5F, 8}, {5, 6.5F, 9}, {4, 6.5F, 9}});
    }

    @Test
    void aPaneWestSideStandsAtItsBounds() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, WEST, PANE, QuadPlacement.NONE, 4, 6, 8);

        assertCorners(corners, new float[][] {
            {4 + PANE_FROM, 6, 8}, {4 + PANE_FROM, 6, 9}, {4 + PANE_FROM, 7, 9}, {4 + PANE_FROM, 7, 8}});
    }

    @Test
    void aPaneEastSideStandsAtItsBounds() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, EAST, PANE, QuadPlacement.NONE, 4, 6, 8);

        assertCorners(corners, new float[][] {
            {4 + PANE_TO, 6, 8}, {4 + PANE_TO, 6, 9}, {4 + PANE_TO, 7, 9}, {4 + PANE_TO, 7, 8}});
    }

    @Test
    void aBladeCrossesOnlyItsBounds() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, FIRST_BLADE, GRASS, QuadPlacement.NONE, 4, 6, 8);

        assertCorners(corners, new float[][] {
            {4 + BLADE_FROM, 6, 8 + BLADE_FROM}, {4 + BLADE_TO, 6, 8 + BLADE_TO},
            {4 + BLADE_TO, 6 + BLADE_TOP, 8 + BLADE_TO}, {4 + BLADE_FROM, 6 + BLADE_TOP, 8 + BLADE_FROM}});
    }

    @Test
    void aFlatWaterTopSitsAtItsOwnHeight() throws IOException {
        List<float[]> corners = written(FINEST_LEVEL, UP, STILL_WATER, QuadPlacement.NONE, 4, 6, 8);
        float top = 6 + STILL_WATER_STEPS / FluidCorners.STEPS;

        assertCorners(corners, new float[][] {{4, top, 8}, {5, top, 8}, {5, top, 9}, {4, top, 9}});
    }

    private List<float[]> written(int level, int face, int modelId, int placement, int x, int y, int z)
            throws IOException {
        MeshBuffer buffer = new MeshBuffer();
        long data = Quad.data(0, modelId, buffer.colorIndex(MeshBuffer.WHITE, placement));
        int group = face >= Quad.FIRST_BLADE_FACE ? QuadGroups.DOUBLE_SIDED : face;
        buffer.add(group, Quad.of(data, face, x, y, z, 1, 1), OcclusionWord.NONE);
        CellMesh mesh = buffer.freeze(CellKey.pack(level, 0, 0, 0), OccupancyMask.EMPTY);
        Path file = folder.resolve("cell.obj");

        ObjWriter.write(mesh, SOURCE, file);

        List<float[]> corners = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            if (line.startsWith("v ")) {
                String[] parts = line.split(" ", -1);
                corners.add(new float[] {
                    Float.parseFloat(parts[1]), Float.parseFloat(parts[2]), Float.parseFloat(parts[3])});
            }
        }

        return corners;
    }

    private static ModelSource source(Map<Integer, BakedModel> models) {
        return new ModelSource() {
            @Override
            public int getModelCount() {
                return models.size();
            }

            @Override
            public BakedModel getModel(int modelId) {
                return models.get(modelId);
            }

            @Override
            public AtlasFaces takeAtlasFaces(int modelId) {
                throw new UnsupportedOperationException("the OBJ writer reads models, never atlas faces");
            }
        };
    }

    private static float[] topInsets(float top) {
        float[] insets = ShapedModels.createInsets();
        insets[UP] = 1 - top;
        return insets;
    }

    private static float[] topBounds(float top) {
        float[] bounds = BakedModel.fullBounds();
        bounds[BakedModel.MAX_Y] = top;
        return bounds;
    }

    private static float[] paneInsets() {
        float[] insets = ShapedModels.createInsets();
        insets[WEST] = PANE_FROM;
        insets[EAST] = 1 - PANE_TO;
        return insets;
    }

    private static float heightVoxels(int steps) {
        return steps / (float) FluidCorners.STEPS;
    }

    private static void assertCorners(List<float[]> corners, float[][] expected) {
        assertEquals(expected.length, corners.size());
        for (int corner = 0; corner < expected.length; corner++) {
            for (int axis = 0; axis < expected[corner].length; axis++) {
                assertEquals(expected[corner][axis], corners.get(corner)[axis], TOLERANCE,
                        "corner " + corner + " axis " + axis);
            }
        }
    }
}
