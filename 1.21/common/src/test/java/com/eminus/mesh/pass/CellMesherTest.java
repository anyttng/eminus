package com.eminus.mesh.pass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.output.MeshBuffer;
import com.eminus.mesh.quad.PlaneAxes;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.quad.QuadOffset;
import com.eminus.mesh.rig.FakeModels;
import com.eminus.mesh.rig.FakeTints;
import com.eminus.mesh.voxel.FluidCorners;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CellMesherTest {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int LAST = SIDE_VOXELS - 1;

    private static final int AIR = VoxelEntry.AIR_STATE_ID;
    private static final int STONE = 1;
    private static final int GLASS = 2;
    private static final int LAVA = 3;
    private static final int TINT_A = 4;
    private static final int TINT_B = 5;
    private static final int WATER = 6;
    private static final int WATERLOGGED = 7;
    private static final int WET_LEAVES = 8;
    private static final int GRASS = 9;
    private static final int OPAQUE_LEAVES = 19;
    private static final int CUTOUT_LEAVES = 20;
    private static final int GRASS_BLOCK = 23;
    private static final int VARIED = 26;
    private static final int FLOWING_WATER = 28;

    private static final int STONE_MODEL = 10;
    private static final int GLASS_MODEL = 11;
    private static final int LAVA_MODEL = 12;
    private static final int TINT_A_MODEL = 13;
    private static final int TINT_B_MODEL = 14;
    private static final int WATER_MODEL = 15;
    private static final int WATERLOGGED_MODEL = 16;
    private static final int WET_LEAVES_MODEL = 17;
    private static final int GRASS_MODEL = 18;
    private static final int OPAQUE_LEAVES_MODEL = 21;
    private static final int CUTOUT_LEAVES_MODEL = 22;
    private static final int GRASS_BLOCK_MODEL = 24;
    private static final int SUBMERGED_WATER_MODEL = 25;
    private static final int VARIED_MODEL = 27;
    private static final int FLOWING_WATER_MODEL = 29;
    private static final int SOURCE_LAVA = 30;
    private static final int FLOWING_LAVA = 31;
    private static final int SOURCE_LAVA_MODEL = 32;
    private static final int FLOWING_LAVA_MODEL = 33;
    private static final int SUBMERGED_LAVA_MODEL = 34;
    private static final int HEADED = 35;
    private static final int HEADED_MODEL = 36;
    private static final int SLAB = 37;
    private static final int SLAB_MODEL = 38;
    private static final int SEA = 39;
    private static final int SEA_MODEL = 40;
    private static final int SEA_SUBMERGED_MODEL = 41;
    private static final int SNOW = 42;
    private static final int SNOW_MODEL = 43;
    private static final int MOVED_LEAVES = 44;
    private static final int MOVED_LEAVES_MODEL = 45;
    private static final int CUTOUT_LEAVES_TWIN_MODEL = 46;
    private static final int FLOWER_BED = 47;
    private static final int FLOWER_BED_MODEL = 48;
    private static final int LOW_PETALS_MODEL = 49;
    private static final int STEM_MODEL = 50;
    private static final int LAYERED_ICE = 51;
    private static final int ICE_MODEL = 52;
    private static final int STONE_OVERLAY_MODEL = 53;
    private static final float PIECE_INSET_VOXELS = 0.5F;
    private static final int OVERLAID_ROW = 3;
    private static final int ICE_LEVEL = 2;
    private static final int ICE_BLOCKS = 1;
    private static final int FLAT_FACE_COUNT = 2;
    private static final int GROUND_LEVEL = 2;
    private static final int SEA_FLUID = 2;
    private static final int SEABED_Y = 10;
    private static final int SEA_TOP_Y = 14;
    private static final int SHALLOW_TOP_Y = 3;
    private static final int DEEP_SEABED_Y = 20;
    private static final int HEAD_FACE_COUNT = 2;
    private static final int HEADED_VOXELS = 3;
    private static final int VARIED_ROW = 4;
    private static final int GRASS_ROW = 0;
    private static final int PLAINS = 5;
    private static final int PLAINS_GREEN = 0x91BD59;
    private static final int SWAMP_GREEN = 0x6A7039;
    private static final int PLAINS_WIDTH_BLOCKS = 8;
    private static final int NO_BLEND = 0;
    private static final int FIRST_CAP_BIOME = 1;
    private static final int CAPPED_LAYER_COUNT = 16;

    private static final int BIOME = 3;
    private static final int FULL_SKY = 15;
    private static final int NO_BLOCK_LIGHT = 0;
    private static final int GRADIENT_BASE = 12;
    private static final int GRADIENT_SPAN_BLOCKS = 4;
    private static final int TORCH_BLOCK_LIGHT = 14;
    private static final int BORDER_SKY = 9;
    private static final int SEABED_LIGHT = VoxelEntry.light(BORDER_SKY, NO_BLOCK_LIGHT);
    private static final int FLOOR_BOTTOM_QUAD_COUNT = 4;
    private static final int FLOOR_EDGE_QUAD_COUNT = 2;
    private static final int GLASS_FACES_IN_AIR = 5;
    private static final int CUBE_SIDE_BLOCKS = 2;
    private static final int CUBE_FACE_COUNT = 6;
    private static final int CANOPY_SIDE_BLOCKS = 3;
    private static final int SEE_THROUGH_DAMPENING = 1;
    private static final int NEIGHBOR_X = 2;
    private static final int WATERLOGGED_FACE_COUNT = QuadGroups.DIRECTIONAL_COUNT * 2;
    private static final int LAST_IN_FIRST_CHUNK = 15;
    private static final long FIRST_CHUNK = ColumnCoverage.pack(0, 0);
    private static final long SECOND_CHUNK = ColumnCoverage.pack(1, 0);
    private static final int NO_QUAD = -1;
    private static final int MIN_BLOCK_Y = -64;
    private static final CellFrame FRAME = new CellFrame(MIN_BLOCK_Y);
    private static final float OFFSET_TOLERANCE = 1.0F / 512.0F;
    private static final int COARSE_LEVEL = 1;
    private static final int LAVA_FLUID = 1;
    private static final float SOURCE_HEIGHT_VOXELS = 8.0F / 9.0F;
    private static final float FLOWING_HEIGHT_VOXELS = 6.0F / 9.0F;
    private static final int LAYER_COUNT = 3;
    private static final int FIRST_LAYER = 4;
    private static final int LAYER_STRIDE_BLOCKS = 2;
    private static final int LAYER_SIDE_BLOCKS = 4;

    private final Map<Integer, Integer> opacities = new HashMap<>();
    private final FakeModels models = new FakeModels();
    private final FakeTints tints = new FakeTints();
    private final StateOpacity opacity = new StateOpacity() {
        @Override
        public int getOpacity(int stateId) {
            return opacities.getOrDefault(stateId, 0);
        }

        @Override
        public boolean isCover(int stateId) {
            return stateId == SNOW;
        }
    };

    private int bakeRequestCount;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void oneCubeInEmptyAirShowsOneQuadPerFaceGroup() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(16, 16, 16, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getQuadCount());
        for (int group = 0; group < QuadGroups.DIRECTIONAL_COUNT; group++) {
            assertEquals(1, mesh.getGroupCount(group));
        }

        assertEquals(0, mesh.getGroupCount(QuadGroups.DOUBLE_SIDED));
        assertEquals(0, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
    }

    @Test
    void everyGroupOrdersItsSolidQuadsFirstAndCountsThem() {
        defineBlocks();
        models.solidFaces(STONE_MODEL, FaceMask.ALL);
        Cell cell = blank();
        cell.trySet(8, 8, 8, block(GLASS));
        cell.trySet(20, 20, 20, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), 0);

        for (int group = 0; group < QuadGroups.DIRECTIONAL_COUNT; group++) {
            assertEquals(2, mesh.getGroupCount(group));
            assertEquals(1, mesh.getGroupSolid(group));
            assertEquals(STONE_MODEL, Quad.modelId(mesh.getQuad(mesh.getGroupStart(group))));
            assertEquals(GLASS_MODEL, Quad.modelId(mesh.getQuad(mesh.getGroupStart(group) + 1)));
        }
    }

    @Test
    void aLayeredFaceMeshesIntoItsMergedBaseQuadAndAnOverlayQuadOfTheSameCornersAfterIt() {
        defineBlocks();
        models.solidFaces(STONE_MODEL, FaceMask.ALL);
        int sides = FaceMask.NORTH | FaceMask.SOUTH | FaceMask.WEST | FaceMask.EAST;
        models.overlay(STONE_MODEL, STONE_OVERLAY_MODEL,
                ModelMetadata.pack(sides, FaceMask.NONE, FaceMask.NONE, 0, 0));
        Cell cell = blank();
        for (int x = 0; x < OVERLAID_ROW; x++) {
            cell.trySet(10 + x, 10, 10, block(STONE));
        }

        CellMesh mesh = mesh(cell, airAround(), 0);

        for (Direction direction : Direction.values()) {
            int group = direction.get3DDataValue();
            int start = mesh.getGroupStart(group);
            boolean hasSide = (sides & FaceMask.bit(direction)) != 0;
            assertEquals(hasSide ? 2 : 1, mesh.getGroupCount(group), direction.toString());
            assertEquals(1, mesh.getGroupSolid(group), direction.toString());
            assertEquals(STONE_MODEL, Quad.modelId(mesh.getQuad(start)), direction.toString());
            if (hasSide) {
                long base = mesh.getQuad(start);
                long overlay = mesh.getQuad(start + 1);
                assertEquals(STONE_OVERLAY_MODEL, Quad.modelId(overlay), direction.toString());
                assertEquals(base, Quad.withModelId(overlay, STONE_MODEL), direction.toString());
                assertEquals(mesh.getOcclusion(start), mesh.getOcclusion(start + 1), direction.toString());
            }
        }

        long north = mesh.getQuad(mesh.getGroupStart(Direction.NORTH.get3DDataValue()));
        assertEquals(OVERLAID_ROW, Quad.widthVoxels(north));
    }

    @Test
    void aFullFloorShowsFourQuadsOnTopAndKeepsItsCoveredEdgesInBorderGroups() {
        defineBlocks();
        CellMesh mesh = mesh(floor(), ground(), 0);

        assertEquals(4, mesh.getGroupCount(Direction.UP.get3DDataValue()));
        assertEquals(4, mesh.getGroupStart(QuadGroups.FIRST_BORDER));
        for (int index = 0; index < mesh.getGroupStart(QuadGroups.FIRST_BORDER); index++) {
            long quad = mesh.getQuad(index);
            assertEquals(Quad.MAX_SIDE_VOXELS, Quad.widthVoxels(quad));
            assertEquals(Quad.MAX_SIDE_VOXELS, Quad.heightVoxels(quad));
        }

        assertEquals(FLOOR_BOTTOM_QUAD_COUNT, mesh.getGroupCount(QuadGroups.border(Direction.DOWN)));
        for (Direction hasSide : Direction.Plane.HORIZONTAL) {
            assertEquals(FLOOR_EDGE_QUAD_COUNT, mesh.getGroupCount(QuadGroups.border(hasSide)));
        }

        assertEquals(0, mesh.getGroupCount(QuadGroups.border(Direction.UP)));
    }

    @Test
    void theFaceBetweenStoneAndGlassBelongsToStoneAndTheGlassSideIsDropped() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(10, 10, 10, block(STONE));
        cell.trySet(11, 10, 10, block(GLASS));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.EAST, 10, 10, 10, STONE_MODEL));
        assertTrue(isAbsent(mesh, Direction.WEST, 11, 10, 10));
        assertEquals(QuadGroups.DIRECTIONAL_COUNT + GLASS_FACES_IN_AIR, mesh.getQuadCount());
    }

    @Test
    void lavaCarriesItsEmissionThroughADarkNeighbor() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getQuadCount());
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            assertEquals(VoxelEntry.light(FULL_SKY, ModelMetadata.MAX_EMISSION), Quad.light(mesh.getQuad(index)));
        }
    }

    @Test
    void aLightGradientSplitsTheFloorAtEveryLevel() {
        defineBlocks();
        CellMesh fine = mesh(litFloor(), ground(), 0);
        CellMesh coarse = mesh(litFloor(), ground(), 2);

        assertEquals(SIDE_VOXELS * 2, fine.getGroupCount(Direction.UP.get3DDataValue()));
        assertEquals(SIDE_VOXELS * 2, coarse.getGroupCount(Direction.UP.get3DDataValue()));
    }

    @Test
    void torchLightReachesTheFloorAtLevelTwo() {
        defineBlocks();
        Cell cell = floor();
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                cell.trySet(x, 1, z, VoxelEntry.pack(AIR, BIOME, VoxelEntry.light(FULL_SKY, TORCH_BLOCK_LIGHT)));
            }
        }

        CellMesh mesh = mesh(cell, ground(), 2);

        assertEquals(4, mesh.getGroupCount(Direction.UP.get3DDataValue()));
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == Direction.UP.get3DDataValue()) {
                assertEquals(VoxelEntry.light(FULL_SKY, TORCH_BLOCK_LIGHT), Quad.light(quad));
            }
        }
    }

    @Test
    void anUnbakedStateAbortsTheMeshAndAsksForTheBake() {
        defineBlocks();
        models.unbake(STONE);
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(STONE));

        assertNull(mesh(cell, airAround(), 0));
        assertEquals(1, models.getRequestCount());
    }

    @Test
    void aGroupPastItsCapTruncates() {
        defineBlocks();
        Cell cell = blank();

        for (int y = 0; y < SIDE_VOXELS; y++) {
            for (int z = 0; z < SIDE_VOXELS; z++) {
                for (int x = 0; x < SIDE_VOXELS; x++) {
                    cell.trySet(x, y, z, block((x + y + z) % 2 == 0 ? TINT_A : TINT_B));
                }
            }
        }

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertNotNull(mesh);
        assertEquals(MeshBuffer.MAX_QUADS_PER_GROUP, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
    }

    @Test
    void aSolidBlockOfOneTranslucentModelShowsItsOuterShellAlone() {
        defineBlocks();
        Cell cell = blank();

        for (int y = 0; y < CUBE_SIDE_BLOCKS; y++) {
            for (int z = 0; z < CUBE_SIDE_BLOCKS; z++) {
                for (int x = 0; x < CUBE_SIDE_BLOCKS; x++) {
                    cell.trySet(x, y, z, block(TINT_A));
                }
            }
        }

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertNotNull(mesh);
        assertEquals(CUBE_FACE_COUNT, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
    }

    @Test
    void parallelTranslucentLayersComeOutFarthestFirstFromTheSideEachFaceShows() {
        defineBlocks();
        for (Direction.Axis axis : Direction.Axis.values()) {
            Cell cell = blank();
            for (int layer = 0; layer < LAYER_COUNT; layer++) {
                int along = FIRST_LAYER + layer * LAYER_STRIDE_BLOCKS;
                for (int v = 0; v < LAYER_SIDE_BLOCKS; v++) {
                    for (int u = 0; u < LAYER_SIDE_BLOCKS; u++) {
                        cell.trySet(PlaneAxes.x(axis, u, v, along), PlaneAxes.y(axis, u, v, along),
                                PlaneAxes.z(axis, u, v, along), block(TINT_A));
                    }
                }
            }

            CellMesh mesh = mesh(cell, airAround(), 0);

            for (Direction face : Direction.values()) {
                if (face.getAxis() != axis) {
                    continue;
                }

                boolean isPositive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                int previous = isPositive ? Integer.MIN_VALUE : Integer.MAX_VALUE;
                int seen = 0;
                int start = mesh.getGroupStart(QuadGroups.TRANSLUCENT);
                for (int index = start; index < start + mesh.getGroupCount(QuadGroups.TRANSLUCENT); index++) {
                    long quad = mesh.getQuad(index);
                    if (Quad.face(quad) != face.get3DDataValue()) {
                        continue;
                    }

                    int at = axis.choose(Quad.x(quad), Quad.y(quad), Quad.z(quad));
                    assertTrue(isPositive ? at > previous : at < previous,
                            face + " layer at " + at + " drawn after one at " + previous);
                    previous = at;
                    seen++;
                }

                assertEquals(LAYER_COUNT, seen, face + " layers");
            }
        }
    }

    @Test
    void aTranslucentFaceTheGameSkipsIsDroppedBetweenDifferentModels() {
        defineBlocks();
        models.skipBetween(TINT_A, TINT_B);
        Cell cell = blank();
        cell.trySet(10, 10, 10, block(TINT_A));
        cell.trySet(11, 10, 10, block(TINT_B));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(isAbsent(mesh, Direction.EAST, 10, 10, 10));
        assertTrue(isAbsent(mesh, Direction.WEST, 11, 10, 10));
    }

    @Test
    void aFaceBetweenTwoDifferentTranslucentModelsSurvives() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(TINT_A));
        cell.trySet(NEIGHBOR_X, 1, 1, block(TINT_B));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertNotNull(mesh);
        assertTrue(has(mesh, Direction.EAST, 1, 1, 1, TINT_A_MODEL));
    }

    @Test
    void anUnbakedNeighborAbortsTheMeshAndAsksForTheBake() {
        defineBlocks();
        models.unbake(GLASS);
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(TINT_A));
        cell.trySet(NEIGHBOR_X, 1, 1, block(GLASS));

        assertNull(mesh(cell, airAround(), 0));
        assertEquals(1, models.getRequestCount());
    }

    @Test
    void aWaterloggedBlockShowsItsOwnFacesAndTheWaters() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 5, 5, block(WATERLOGGED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(WATERLOGGED_FACE_COUNT, mesh.getQuadCount());
        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
        assertTrue(has(mesh, Direction.EAST, 5, 5, 5, WATERLOGGED_MODEL));
        assertTrue(has(mesh, Direction.EAST, 5, 5, 5, WATER_MODEL));
    }

    @Test
    void aPureWaterBlockAsksForNoSecondModel() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 5, 5, block(WATER));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getQuadCount());
        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
    }

    @Test
    void twoWaterloggedNeighborsShareNoWaterSurface() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(WATERLOGGED));
        cell.trySet(NEIGHBOR_X, 1, 1, block(WATERLOGGED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertFalse(has(mesh, Direction.EAST, 1, 1, 1, WATER_MODEL));
        assertFalse(has(mesh, Direction.WEST, NEIGHBOR_X, 1, 1, WATER_MODEL));
        assertTrue(has(mesh, Direction.WEST, 1, 1, 1, WATER_MODEL));
        assertTrue(has(mesh, Direction.EAST, NEIGHBOR_X, 1, 1, WATER_MODEL));
    }

    @Test
    void aWaterBlockShowsNoSurfaceTowardsAWaterloggedNeighbor() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(WATERLOGGED));
        cell.trySet(NEIGHBOR_X, 1, 1, block(WATER));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertFalse(has(mesh, Direction.WEST, NEIGHBOR_X, 1, 1, WATER_MODEL));
        assertFalse(has(mesh, Direction.EAST, 1, 1, 1, WATER_MODEL));
        assertTrue(has(mesh, Direction.EAST, NEIGHBOR_X, 1, 1, WATER_MODEL));
    }

    @Test
    void anOpaqueWaterloggedBlockStillShowsItsWater() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 5, 5, block(WET_LEAVES));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(WATERLOGGED_FACE_COUNT, mesh.getQuadCount());
        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getGroupCount(QuadGroups.TRANSLUCENT));
    }

    @Test
    void anUnbakedFluidAbortsTheMeshAndAsksForTheBake() {
        defineBlocks();
        models.unbakeFluid(WATERLOGGED);
        Cell cell = blank();
        cell.trySet(1, 1, 1, block(WATERLOGGED));

        assertNull(mesh(cell, airAround(), 0));
        assertEquals(1, models.getRequestCount());
    }

    @Test
    void aBladedVoxelEmitsTwoBladesAndNoneOfTheSixFaces() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(GRASS));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(Quad.BLADE_COUNT, mesh.getQuadCount());
        assertEquals(Quad.BLADE_COUNT, mesh.getGroupCount(QuadGroups.DOUBLE_SIDED));
        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            assertTrue(hasBlade(mesh, blade, 5, 6, 7, GRASS_MODEL), "blade " + blade);
        }
    }

    @Test
    void aBladedVoxelWithSideFacesEmitsThemBesideItsBlades() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(HEADED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(Quad.BLADE_COUNT + HEAD_FACE_COUNT, mesh.getQuadCount());
        assertTrue(has(mesh, Direction.EAST, 5, 6, 7, HEADED_MODEL));
        assertTrue(has(mesh, Direction.WEST, 5, 6, 7, HEADED_MODEL));
        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            assertTrue(hasBlade(mesh, blade, 5, 6, 7, HEADED_MODEL), "blade " + blade);
        }
    }

    @Test
    void aVoxelWithPiecesEmitsEachPieceBesideItsOwnFaces() {
        defineBlocks();
        int flat = ModelMetadata.pack(FaceMask.DOWN | FaceMask.UP, FaceMask.NONE, FaceMask.NONE, 0, 0);
        models.define(FLOWER_BED, FLOWER_BED_MODEL, flat);
        models.describe(LOW_PETALS_MODEL, flat);
        models.describe(STEM_MODEL,
                ModelMetadata.pack(FaceMask.NONE, FaceMask.NONE, FaceMask.NONE, 0, ModelMetadata.BLADED));
        models.pieces(FLOWER_BED_MODEL, LOW_PETALS_MODEL, STEM_MODEL);
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(FLOWER_BED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(FLAT_FACE_COUNT * 2 + Quad.BLADE_COUNT, mesh.getQuadCount());
        assertTrue(has(mesh, Direction.UP, 5, 6, 7, FLOWER_BED_MODEL));
        assertTrue(has(mesh, Direction.UP, 5, 6, 7, LOW_PETALS_MODEL));
        assertTrue(has(mesh, Direction.DOWN, 5, 6, 7, LOW_PETALS_MODEL));
        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            assertTrue(hasBlade(mesh, blade, 5, 6, 7, STEM_MODEL), "blade " + blade);
        }
    }

    @Test
    void aPieceWithAnOverlayEmitsItsLayerOnTheFacesTheLayerHolds() {
        defineBlocks();
        int flat = ModelMetadata.pack(FaceMask.DOWN | FaceMask.UP, FaceMask.NONE, FaceMask.NONE, 0, 0);
        models.define(FLOWER_BED, FLOWER_BED_MODEL, flat);
        models.describe(LOW_PETALS_MODEL, flat);
        models.pieces(FLOWER_BED_MODEL, LOW_PETALS_MODEL);
        models.overlay(LOW_PETALS_MODEL, STONE_OVERLAY_MODEL,
                ModelMetadata.pack(FaceMask.UP, FaceMask.NONE, FaceMask.NONE, 0, 0));
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(FLOWER_BED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.UP, 5, 6, 7, STONE_OVERLAY_MODEL));
        assertFalse(has(mesh, Direction.DOWN, 5, 6, 7, STONE_OVERLAY_MODEL));
    }

    @Test
    void aTranslucentPieceFaceIsOrderedByItsPlaneAmongTheOtherTranslucentFaces() {
        defineBlocks();
        int translucentTop = ModelMetadata.pack(FaceMask.UP, FaceMask.NONE, FaceMask.NONE, 0,
                ModelMetadata.TRANSLUCENT);
        models.define(FLOWER_BED, FLOWER_BED_MODEL, translucentTop);
        models.describe(LOW_PETALS_MODEL, translucentTop);
        models.inset(LOW_PETALS_MODEL, Direction.UP, PIECE_INSET_VOXELS);
        models.pieces(FLOWER_BED_MODEL, LOW_PETALS_MODEL);
        Cell cell = blank();
        cell.trySet(5, 3, 7, block(TINT_A));
        cell.trySet(5, 6, 7, block(FLOWER_BED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(indexOf(mesh, Direction.UP, 5, 3, 7, TINT_A_MODEL)
                < indexOf(mesh, Direction.UP, 5, 6, 7, LOW_PETALS_MODEL));
    }

    @Test
    void slopedFacesOfNeighboringVoxelsNeverMerge() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(HEADED));
        cell.trySet(5, 6, 8, block(HEADED));
        cell.trySet(5, 7, 7, block(HEADED));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(HEADED_VOXELS * (Quad.BLADE_COUNT + HEAD_FACE_COUNT), mesh.getQuadCount());
        assertTrue(has(mesh, Direction.EAST, 5, 6, 8, HEADED_MODEL));
        assertTrue(has(mesh, Direction.EAST, 5, 7, 7, HEADED_MODEL));
    }

    @Test
    void facesOfAModelThePackMovesStayOneVoxelWideAtLevelZeroAndMergeAbove() {
        defineBlocks();
        models.define(MOVED_LEAVES, MOVED_LEAVES_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, ModelMetadata.MOVED));
        opacities.put(MOVED_LEAVES, StateTable.FULL_OPACITY);

        assertEquals(CUBE_FACE_COUNT * CUBE_SIDE_BLOCKS * CUBE_SIDE_BLOCKS, mesh(cube(MOVED_LEAVES), airAround(), 0).getQuadCount());
        assertEquals(CUBE_FACE_COUNT, mesh(cube(MOVED_LEAVES), airAround(), COARSE_LEVEL).getQuadCount());
    }

    @Test
    void everyClassCutsTowardsAColumnNeverIngestedUntilItsNeighborLands() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(LAST_IN_FIRST_CHUNK, 16, 5, block(STONE));
        cell.trySet(LAST_IN_FIRST_CHUNK, 16, 9, block(WATER));
        cell.trySet(LAST_IN_FIRST_CHUNK, 16, 13, block(GLASS));

        CellMesh uncovered = mesh(cell, airAround(), coverage(FIRST_CHUNK));

        assertEquals(VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT),
                lightAt(uncovered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 5, STONE_MODEL));
        assertEquals(VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT), lightAt(uncovered, Direction.EAST,
                LAST_IN_FIRST_CHUNK, 16, 9, models.getOneSidedModelId(WATER_MODEL)));
        assertFalse(has(uncovered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 9, WATER_MODEL));
        assertEquals(VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT),
                lightAt(uncovered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 13, GLASS_MODEL));

        cell.trySet(LAST_IN_FIRST_CHUNK + 1, 16, 5, block(STONE));
        cell.trySet(LAST_IN_FIRST_CHUNK + 1, 16, 9, block(WATER));
        CellMesh covered = mesh(cell, airAround(), coverage(FIRST_CHUNK, SECOND_CHUNK));

        assertFalse(has(covered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 5, STONE_MODEL));
        assertFalse(has(covered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 9, WATER_MODEL));
        assertFalse(has(covered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 9, models.getOneSidedModelId(WATER_MODEL)));
        assertTrue(has(covered, Direction.EAST, LAST_IN_FIRST_CHUNK, 16, 13, GLASS_MODEL));
    }

    @Test
    void aFluidSideAgainstABlockItsOverlayDrawsOnIsOneSided() {
        defineSea();
        models.overlayAgainst(SEA, GLASS);
        Cell cell = blank();
        cell.trySet(5, SEA_TOP_Y, 5, block(SEA));
        cell.trySet(6, SEA_TOP_Y, 5, block(GLASS));
        cell.trySet(4, SEA_TOP_Y, 5, block(TINT_A));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.EAST, 5, SEA_TOP_Y, 5, models.getOneSidedModelId(SEA_MODEL)));
        assertFalse(has(mesh, Direction.EAST, 5, SEA_TOP_Y, 5, SEA_MODEL));
        assertTrue(has(mesh, Direction.WEST, 5, SEA_TOP_Y, 5, SEA_MODEL));
    }

    @Test
    void aSeaOnTheCutFacesBackIntoItselfWithTheLookAndLightOfItsSeabed() {
        defineSea();
        Cell cell = blank();
        cell.trySet(LAST_IN_FIRST_CHUNK, SEABED_Y, 5, block(STONE));
        cell.trySet(LAST_IN_FIRST_CHUNK, SEABED_Y + 1, 5, VoxelEntry.pack(SEA, BIOME, SEABED_LIGHT));
        for (int y = SEABED_Y + 2; y <= SEA_TOP_Y; y++) {
            cell.trySet(LAST_IN_FIRST_CHUNK, y, 5, block(SEA));
        }

        CellMesh uncovered = mesh(cell, airAround(), coverage(FIRST_CHUNK));

        assertTrue(has(uncovered, Direction.EAST, LAST_IN_FIRST_CHUNK, SEA_TOP_Y, 5,
                models.getOneSidedModelId(SEA_MODEL)));
        assertTrue(has(uncovered, Direction.EAST, LAST_IN_FIRST_CHUNK, SEABED_Y + 1, 5,
                models.getOneSidedModelId(SEA_SUBMERGED_MODEL)));
        int submergedInward = models.inwardModelId(STONE_MODEL, SEA_SUBMERGED_MODEL);
        int surfaceInward = models.inwardModelId(STONE_MODEL, SEA_MODEL);
        assertEquals(SEABED_LIGHT, lightAt(uncovered, Direction.WEST, LAST_IN_FIRST_CHUNK, SEABED_Y + 1, 5,
                submergedInward));
        assertEquals(SEABED_LIGHT, lightAt(uncovered, Direction.WEST, LAST_IN_FIRST_CHUNK, SEA_TOP_Y, 5,
                surfaceInward));
        assertEquals(Direction.WEST.get3DDataValue(),
                groupOf(uncovered, Direction.WEST, LAST_IN_FIRST_CHUNK, SEABED_Y + 1, 5, submergedInward));

        CellMesh covered = mesh(cell, airAround(), coverage(FIRST_CHUNK, SECOND_CHUNK));

        assertTrue(has(covered, Direction.EAST, LAST_IN_FIRST_CHUNK, SEA_TOP_Y, 5, SEA_MODEL));
        assertFalse(has(covered, Direction.WEST, LAST_IN_FIRST_CHUNK, SEABED_Y + 1, 5, submergedInward));
        assertFalse(has(covered, Direction.WEST, LAST_IN_FIRST_CHUNK, SEA_TOP_Y, 5, surfaceInward));
    }

    @Test
    void aSeaDeeperThanItsCellFindsItsSeabedInTheCellBelow() {
        defineSea();
        Cell cell = blank();
        for (int y = 0; y <= SHALLOW_TOP_Y; y++) {
            cell.trySet(LAST_IN_FIRST_CHUNK, y, 5, block(SEA));
        }

        Map<Direction, Cell> around = airAround();
        Cell below = blank();
        below.trySet(LAST_IN_FIRST_CHUNK, DEEP_SEABED_Y, 5, block(STONE));
        below.trySet(LAST_IN_FIRST_CHUNK, DEEP_SEABED_Y + 1, 5, VoxelEntry.pack(SEA, BIOME, SEABED_LIGHT));
        for (int y = DEEP_SEABED_Y + 2; y < SIDE_VOXELS; y++) {
            below.trySet(LAST_IN_FIRST_CHUNK, y, 5, block(SEA));
        }
        around.put(Direction.DOWN, below);

        CellMesh mesh = mesh(cell, around, coverage(FIRST_CHUNK));

        assertEquals(SEABED_LIGHT, lightAt(mesh, Direction.WEST, LAST_IN_FIRST_CHUNK, 0, 5,
                models.inwardModelId(STONE_MODEL, SEA_SUBMERGED_MODEL)));
        assertEquals(SEABED_LIGHT, lightAt(mesh, Direction.WEST, LAST_IN_FIRST_CHUNK, SHALLOW_TOP_Y, 5,
                models.inwardModelId(STONE_MODEL, SEA_MODEL)));
    }

    @Test
    void waterBelowTheSameFluidTakesItsSubmergedModelAndOnlyTheSurfaceVoxelStopsShort() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 8, 4, block(WATERLOGGED));
        cell.trySet(4, 9, 4, block(WATER));
        cell.trySet(4, 10, 4, block(WATER));
        cell.trySet(4, 11, 4, block(WATER));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.EAST, 4, 11, 4, WATER_MODEL));
        assertTrue(has(mesh, Direction.EAST, 4, 9, 4, SUBMERGED_WATER_MODEL));
        assertTrue(has(mesh, Direction.EAST, 4, 8, 4, SUBMERGED_WATER_MODEL));
        assertFalse(has(mesh, Direction.EAST, 4, 9, 4, WATER_MODEL));
        assertFalse(has(mesh, Direction.EAST, 4, 8, 4, WATER_MODEL));
        assertTrue(isAbsent(mesh, Direction.UP, 4, 10, 4));
    }

    @Test
    void twoLevelsOfOneFluidMeetWithoutAFaceAndTheLowerOneTakesItsSubmergedModel() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 9, 4, block(FLOWING_WATER));
        cell.trySet(4, 10, 4, block(WATER));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.EAST, 4, 9, 4, SUBMERGED_WATER_MODEL));
        assertFalse(has(mesh, Direction.EAST, 4, 9, 4, FLOWING_WATER_MODEL));
        assertTrue(isAbsent(mesh, Direction.UP, 4, 9, 4));
        assertTrue(has(mesh, Direction.EAST, 4, 10, 4, WATER_MODEL));
    }

    @Test
    void glassBesideALavaSurfaceKeepsTheFaceTheyShare() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(GLASS));
        cell.trySet(5, 4, 4, block(SOURCE_LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(has(mesh, Direction.EAST, 4, 4, 4, GLASS_MODEL));
    }

    @Test
    void glassBesideSubmergedLavaLosesTheFaceTheyShare() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(GLASS));
        cell.trySet(5, 4, 4, block(SOURCE_LAVA));
        cell.trySet(5, 5, 4, block(SOURCE_LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4));
    }

    @Test
    void twoLavaSurfacesOfOneLevelShareNoFace() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(SOURCE_LAVA));
        cell.trySet(5, 4, 4, block(SOURCE_LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
    }

    @Test
    void aFaceOnTheCellBorderCoveredOnlyByTheNeighborCellGoesToItsBorderGroupOnEveryLevel() {
        defineBlocks();
        for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
            Cell cell = blank();
            cell.trySet(LAST, 4, 4, block(STONE));
            Map<Direction, Cell> around = airAround();
            Cell east = blank();
            east.trySet(0, 4, 4, block(STONE));
            around.put(Direction.EAST, east);

            CellMesh mesh = mesh(cell, around, level);

            assertEquals(QuadGroups.border(Direction.EAST), groupOf(mesh, Direction.EAST, LAST, 4, 4, STONE_MODEL));
            assertEquals(Direction.WEST.get3DDataValue(), groupOf(mesh, Direction.WEST, LAST, 4, 4, STONE_MODEL));
        }
    }

    @Test
    void aBorderFaceIsLitByTheFirstOpenVoxelAboveTheOneFacingIt() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(LAST, 4, 4, block(STONE));
        Map<Direction, Cell> around = airAround();
        Cell east = blank();
        east.trySet(0, 4, 4, block(STONE));
        east.trySet(0, 5, 4, block(STONE));
        east.trySet(0, 6, 4, VoxelEntry.pack(AIR, BIOME, VoxelEntry.light(BORDER_SKY, TORCH_BLOCK_LIGHT)));
        around.put(Direction.EAST, east);

        CellMesh mesh = mesh(cell, around, 0);

        assertEquals(VoxelEntry.light(BORDER_SKY, TORCH_BLOCK_LIGHT),
                lightAt(mesh, Direction.EAST, LAST, 4, 4, STONE_MODEL));
    }

    @Test
    void aBorderFaceWithNothingOpenAboveTheFacingVoxelTakesFullSky() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(LAST, LAST, 4, block(STONE));
        Map<Direction, Cell> around = airAround();
        Cell east = blank();
        east.trySet(0, LAST, 4, VoxelEntry.pack(STONE, BIOME, VoxelEntry.light(0, NO_BLOCK_LIGHT)));
        around.put(Direction.EAST, east);

        CellMesh mesh = mesh(cell, around, 0);

        assertEquals(VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT),
                lightAt(mesh, Direction.EAST, LAST, LAST, 4, STONE_MODEL));
    }

    @Test
    void waterAgainstWaterOnTheCellBorderTakesNoBorderFace() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(LAST, 4, 4, block(WATER));
        Map<Direction, Cell> around = airAround();
        Cell east = blank();
        east.trySet(0, 4, 4, block(WATER));
        around.put(Direction.EAST, east);

        CellMesh mesh = mesh(cell, around, COARSE_LEVEL);

        assertTrue(isAbsent(mesh, Direction.EAST, LAST, 4, 4));
    }

    @Test
    void lavaAgainstLavaOnTheCellBorderTakesABorderFaceOnEveryLevel() {
        defineLava();
        for (int level = DetailLevel.MIN; level <= COARSE_LEVEL; level++) {
            Cell cell = blank();
            cell.trySet(LAST, 4, 4, block(SOURCE_LAVA));
            Map<Direction, Cell> around = airAround();
            Cell east = blank();
            east.trySet(0, 4, 4, block(SOURCE_LAVA));
            around.put(Direction.EAST, east);

            CellMesh mesh = mesh(cell, around, level);

            assertEquals(QuadGroups.border(Direction.EAST),
                    groupOf(mesh, Direction.EAST, LAST, 4, 4, SOURCE_LAVA_MODEL), "level " + level);
        }
    }

    @Test
    void aFaceCoveredInsideTheCellTakesNoBorderFace() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(LAST - 1, 4, 4, block(STONE));
        cell.trySet(LAST, 4, 4, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(isAbsent(mesh, Direction.EAST, LAST - 1, 4, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, LAST, 4, 4));
    }

    @Test
    void iceLayeredOverTheSeaDrawsItsFacesOnItsOwnBlockAndTheSeaBelowIt() {
        defineIce();
        Cell cell = blank();
        cell.trySet(4, 3, 4, block(SEA));
        cell.trySet(5, 3, 4, block(SEA));
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(LAYERED_ICE), 0, 1));
        cell.trySet(5, 4, 4, VoxelEntry.withGaps(block(SEA), 0, 1));

        CellMesh mesh = mesh(cell, airAround(), ICE_LEVEL);

        int icePlacement = placementOf(mesh, Direction.EAST, 4, 4, 4, ICE_MODEL);
        assertEquals(2, VoxelEntry.lowGapOf(icePlacement));
        assertEquals(1, VoxelEntry.highGapOf(icePlacement));
        assertTrue(has(mesh, Direction.DOWN, 4, 4, 4, ICE_MODEL));
        assertEquals(2, VoxelEntry.highGapOf(placementOf(mesh, Direction.UP, 4, 4, 4, SEA_MODEL)));
        assertFalse(has(mesh, Direction.EAST, 4, 4, 4, SEA_MODEL));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
        assertTrue(isAbsent(mesh, Direction.UP, 4, 3, 4));
    }

    @Test
    void aShorterCoarseVoxelLeavesTheSideOfItsTallerNeighborShown() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(STONE));
        long shorter = VoxelEntry.withGaps(block(STONE), 0, 1);
        cell.trySet(5, 4, 4, shorter);

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.EAST, 4, 4, 4, STONE_MODEL));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
        assertEquals(VoxelEntry.gaps(shorter), cornersOf(mesh, Direction.UP, 5, 4, 4));
    }

    @Test
    void coarseVoxelsOfOneHeightHideTheSideTheyShare() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(STONE), 0, 1));
        cell.trySet(5, 4, 4, VoxelEntry.withGaps(block(STONE), 0, 1));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
    }

    @Test
    void snowOverTheGroundHidesTheFacesTheGroundWouldHide() {
        defineSnow();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(STONE));
        cell.trySet(4, 5, 4, block(SNOW));
        cell.trySet(5, 5, 4, block(SNOW));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(isAbsent(mesh, Direction.UP, 4, 4, 4));
        assertTrue(isAbsent(mesh, Direction.EAST, 4, 5, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 5, 4));
        assertTrue(has(mesh, Direction.UP, 4, 5, 4, SNOW_MODEL));
    }

    @Test
    void gappedSnowOverTheGroundHidesTheSidesBelowItsTop() {
        defineSnow();
        Cell cell = blank();
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(SNOW), 0, 1));
        cell.trySet(5, 4, 4, VoxelEntry.withGaps(block(SNOW), 0, 1));
        cell.trySet(4, 4, 5, VoxelEntry.withGaps(block(STONE), 0, 2));

        CellMesh mesh = mesh(cell, airAround(), GROUND_LEVEL);

        assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
        assertTrue(isAbsent(mesh, Direction.NORTH, 4, 4, 5));
        assertTrue(has(mesh, Direction.SOUTH, 4, 4, 4, SNOW_MODEL));
    }

    @Test
    void aFullBlockBesideSnowOverTheGroundKeepsItsSideAndTheSnowHidesItsOwn() {
        defineSnow();
        for (int level : new int[] {COARSE_LEVEL, GROUND_LEVEL}) {
            Cell cell = blank();
            cell.trySet(3, 4, 4, block(SNOW));
            cell.trySet(4, 4, 4, block(SNOW));
            cell.trySet(5, 4, 4, block(STONE));

            CellMesh mesh = mesh(cell, airAround(), level);

            assertTrue(has(mesh, Direction.WEST, 5, 4, 4, STONE_MODEL), "level " + level);
            assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4), "level " + level);
            assertTrue(isAbsent(mesh, Direction.WEST, 4, 4, 4), "level " + level);
            assertTrue(isAbsent(mesh, Direction.EAST, 3, 4, 4), "level " + level);
        }
    }

    @Test
    void aVoxelOverAShorterOneShowsItsBottomAndTheShorterItsTop() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(STONE), 0, 1));
        cell.trySet(4, 5, 4, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.UP, 4, 4, 4, STONE_MODEL));
        assertTrue(has(mesh, Direction.DOWN, 4, 5, 4, STONE_MODEL));
    }

    @Test
    void gappedSideFacesNeverMergeUpwards() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(STONE), 0, 1));
        cell.trySet(4, 5, 4, VoxelEntry.withGaps(block(STONE), 0, 1));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.WEST, 4, 4, 4, STONE_MODEL));
        assertTrue(has(mesh, Direction.WEST, 4, 5, 4, STONE_MODEL));
    }

    @Test
    void partialHeightSideFacesNeverMergeUpwardsOnACoarseLevel() {
        defineBlocks();
        models.define(SLAB, SLAB_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.DOWN, FaceMask.ALL & ~FaceMask.UP, 0, 0));
        models.partialHeight(SLAB_MODEL);
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(SLAB));
        cell.trySet(4, 5, 4, block(SLAB));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.WEST, 4, 4, 4, SLAB_MODEL));
        assertTrue(has(mesh, Direction.WEST, 4, 5, 4, SLAB_MODEL));
    }

    @Test
    void fullHeightSideFacesStillMergeUpwardsOnACoarseLevel() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(GLASS));
        cell.trySet(4, 5, 4, block(GLASS));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.WEST, 4, 4, 4, GLASS_MODEL));
        assertTrue(isAbsent(mesh, Direction.WEST, 4, 5, 4));
    }

    @Test
    void aLavaSourceKeepsItsSideAboveALowerFlowingLevelOnACoarseLevel() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(SOURCE_LAVA));
        cell.trySet(5, 4, 4, block(FLOWING_LAVA));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertTrue(has(mesh, Direction.EAST, 4, 4, 4, SOURCE_LAVA_MODEL));
        assertEquals(FluidCorners.FLAT, cornersOf(mesh, Direction.UP, 4, 4, 4));
    }

    @Test
    void aLavaSourceSlopesIntoALowerFlowingLevelWithNoFaceBetweenThem() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(SOURCE_LAVA));
        cell.trySet(5, 4, 4, block(FLOWING_LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(isAbsent(mesh, Direction.EAST, 4, 4, 4));
        assertTrue(isAbsent(mesh, Direction.WEST, 5, 4, 4));
        int source = cornersOf(mesh, Direction.UP, 4, 4, 4);
        int flow = cornersOf(mesh, Direction.UP, 5, 4, 4);
        assertEquals(FluidCorners.northEast(source), FluidCorners.northWest(flow));
        assertEquals(FluidCorners.southEast(source), FluidCorners.southWest(flow));
        assertTrue(FluidCorners.northWest(source) > FluidCorners.northEast(source));
        assertTrue(FluidCorners.northWest(flow) > FluidCorners.northEast(flow));
    }

    @Test
    void aLavaSideTowardsAirFollowsTheCornersOfItsTop() {
        defineLava();
        Cell cell = blank();
        cell.trySet(4, 4, 4, block(SOURCE_LAVA));
        cell.trySet(5, 4, 4, block(FLOWING_LAVA));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(cornersOf(mesh, Direction.UP, 4, 4, 4), cornersOf(mesh, Direction.NORTH, 4, 4, 4));
    }

    @Test
    void aLavaTopUnderStoneWithEveryCornerFullIsHidden() {
        defineLava();
        Cell cell = blank();
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                cell.trySet(x, 4, z, block(SOURCE_LAVA));
                if (x != 4 || z != 4) {
                    cell.trySet(x, 5, z, block(SOURCE_LAVA));
                }
            }
        }
        cell.trySet(4, 5, 4, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertTrue(isAbsent(mesh, Direction.UP, 4, 4, 4));
    }

    @Test
    void aBladedVoxelLeavesItsSolidNeighborItsOwnFaces() {
        defineBlocks();
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(GRASS));
        cell.trySet(6, 6, 7, block(STONE));

        CellMesh mesh = mesh(cell, airAround(), 0);

        assertEquals(Quad.BLADE_COUNT + CUBE_FACE_COUNT, mesh.getQuadCount());
        assertTrue(has(mesh, Direction.WEST, 6, 6, 7, STONE_MODEL));
    }

    @Test
    void aLeafCanopyShowsItsOuterShellWhetherItsModelIsOpaqueOrCutout() {
        defineBlocks();

        assertEquals(CUBE_FACE_COUNT, mesh(cube(OPAQUE_LEAVES), airAround(), 0).getQuadCount());
        assertEquals(CUBE_FACE_COUNT, mesh(cube(CUTOUT_LEAVES), airAround(), 0).getQuadCount());
    }

    @Test
    void seeThroughLeavesShowTheCanopysInsideFaces() {
        defineBlocks();
        opacities.put(CUTOUT_LEAVES, SEE_THROUGH_DAMPENING);

        CellMesh mesh = mesh(cube(CUTOUT_LEAVES), airAround(), 0);

        assertEquals(CUBE_FACE_COUNT * 2, mesh.getQuadCount());
    }

    @Test
    void aTrunkInsideSeeThroughLeavesShowsItsFacesAndOneInsidePinnedLeavesDoesNot() {
        defineBlocks();
        Cell cell = blank();
        for (int y = 0; y < CANOPY_SIDE_BLOCKS; y++) {
            for (int z = 0; z < CANOPY_SIDE_BLOCKS; z++) {
                for (int x = 0; x < CANOPY_SIDE_BLOCKS; x++) {
                    cell.trySet(x, y, z, block(CUTOUT_LEAVES));
                }
            }
        }

        cell.trySet(1, 1, 1, block(STONE));

        CellMesh pinned = mesh(cell, airAround(), 0);
        opacities.put(CUTOUT_LEAVES, SEE_THROUGH_DAMPENING);
        CellMesh seeThrough = mesh(cell, airAround(), 0);

        for (Direction face : Direction.values()) {
            assertFalse(has(pinned, face, 1, 1, 1, STONE_MODEL), face.getName());
            assertTrue(has(seeThrough, face, 1, 1, 1, STONE_MODEL), face.getName());
        }
    }

    @Test
    void aCoarseLevelDrawsLeavesFromTheirCoarseTwinAndLevelZeroFromTheirOwnModel() {
        defineBlocks();
        models.coarseTwin(CUTOUT_LEAVES_MODEL, CUTOUT_LEAVES_TWIN_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, ModelMetadata.OPAQUE));

        CellMesh fine = mesh(cube(CUTOUT_LEAVES), airAround(), 0);
        CellMesh coarse = mesh(cube(CUTOUT_LEAVES), airAround(), COARSE_LEVEL);

        assertEquals(CUBE_FACE_COUNT, fine.getQuadCount());
        assertEquals(CUBE_FACE_COUNT, coarse.getQuadCount());
        for (int index = 0; index < CUBE_FACE_COUNT; index++) {
            assertEquals(CUTOUT_LEAVES_MODEL, Quad.modelId(fine.getQuad(index)));
            assertEquals(CUTOUT_LEAVES_TWIN_MODEL, Quad.modelId(coarse.getQuad(index)));
        }
    }

    @Test
    void gappedLeafVoxelsHideTheFacesTheyShareWhetherTheirModelIsOpaqueOrCutout() {
        defineBlocks();

        CellMesh opaque = mesh(gappedLeaves(OPAQUE_LEAVES), airAround(), COARSE_LEVEL);
        CellMesh cutout = mesh(gappedLeaves(CUTOUT_LEAVES), airAround(), COARSE_LEVEL);

        assertEquals(opaque.getQuadCount(), cutout.getQuadCount());
        assertTrue(isAbsent(cutout, Direction.EAST, 4, 4, 4));
        assertTrue(isAbsent(cutout, Direction.WEST, 5, 4, 4));
        assertTrue(isAbsent(cutout, Direction.UP, 8, 4, 8));
        assertTrue(isAbsent(cutout, Direction.DOWN, 8, 5, 8));
    }

    @Test
    void aTintedFloorSplitsItsQuadsWhereTheColorChangesAndCarriesBothColors() {
        defineBlocks();
        tints.define(GRASS_ROW, PLAINS, PLAINS_GREEN);
        tints.define(GRASS_ROW, BIOME, SWAMP_GREEN);
        Cell cell = blank();
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                int biome = x < PLAINS_WIDTH_BLOCKS ? PLAINS : BIOME;
                cell.trySet(x, 0, z, VoxelEntry.pack(GRASS_BLOCK, biome, VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT)));
            }
        }

        CellMesh mesh = mesh(cell, ground(), 0);

        int up = Direction.UP.get3DDataValue();
        assertEquals(6, mesh.getGroupCount(up));
        assertEquals(3, mesh.colors().length);
        for (int index = mesh.getGroupStart(up); index < mesh.getGroupStart(up) + mesh.getGroupCount(up); index++) {
            long quad = mesh.getQuad(index);
            int expected = Quad.x(quad) < PLAINS_WIDTH_BLOCKS ? PLAINS_GREEN : SWAMP_GREEN;
            assertEquals(expected, mesh.getColor(quad));
        }
    }

    @Test
    void aVoxelPastTheColorCapKeepsItsOwnGaps() {
        defineBlocks();
        Cell cell = blank();
        int biome = FIRST_CAP_BIOME;
        for (int y = 0; y < CAPPED_LAYER_COUNT; y++) {
            for (int z = 0; z < SIDE_VOXELS; z++) {
                for (int x = (y + z) % 2; x < SIDE_VOXELS; x += 2) {
                    cell.trySet(x, y, z, tinted(biome++));
                }
            }
        }

        long gapped = VoxelEntry.withGaps(tinted(biome), 0, 1);
        cell.trySet(LAST, LAST, LAST, gapped);

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        for (Direction face : Direction.values()) {
            assertEquals(VoxelEntry.gaps(gapped), cornersOf(mesh, face, LAST, LAST, LAST), face.getName());
        }
    }

    @Test
    void aBladedVoxelOfAnOffsetStateCarriesTheOffsetItsBlockPositionGives() {
        defineBlocks();
        BlockState grass = Blocks.SHORT_GRASS.defaultBlockState();
        models.offsetLike(GRASS, grass);
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(GRASS));
        cell.trySet(6, 6, 7, block(GRASS));

        CellMesh mesh = mesh(cell, airAround(), 0);

        Vec3 first = grass.getOffset(EmptyBlockGetter.INSTANCE, new BlockPos(5, MIN_BLOCK_Y + 6, 7));
        Vec3 second = grass.getOffset(EmptyBlockGetter.INSTANCE, new BlockPos(6, MIN_BLOCK_Y + 6, 7));
        assertNotEquals(first, second);
        assertBladesOffset(mesh, 5, 6, 7, first);
        assertBladesOffset(mesh, 6, 6, 7, second);
        assertEquals(MeshBuffer.WHITE, mesh.getColor(bladeAt(mesh, 0, 5, 6, 7)));
    }

    @Test
    void aBladedVoxelOfAStateWithoutAnOffsetFunctionStaysAtTheFirstEntry() {
        defineBlocks();
        BlockState cobweb = Blocks.COBWEB.defaultBlockState();
        assertFalse(cobweb.hasOffsetFunction());
        models.offsetLike(GRASS, cobweb);
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(GRASS));

        CellMesh mesh = mesh(cell, airAround(), 0);

        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            assertEquals(MeshBuffer.UNTINTED, Quad.colorIndex(bladeAt(mesh, blade, 5, 6, 7)), "blade " + blade);
        }
    }

    @Test
    void aCoarseLevelLeavesAnOffsetStateUnshifted() {
        defineBlocks();
        models.offsetLike(GRASS, Blocks.SHORT_GRASS.defaultBlockState());
        Cell cell = blank();
        cell.trySet(5, 6, 7, block(GRASS));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            assertEquals(MeshBuffer.UNTINTED, Quad.colorIndex(bladeAt(mesh, blade, 5, 6, 7)), "blade " + blade);
        }
    }

    @Test
    void aPositionalRowTakesEachBlocksOwnModelAndMergesNoTwoDifferentNeighbors() {
        defineVaried((blockX, blockY, blockZ) -> VARIED_MODEL + Math.floorMod(blockX, 2));
        Cell cell = blank();
        for (int x = 0; x < VARIED_ROW; x++) {
            cell.trySet(x, 0, 0, block(VARIED));
        }

        CellMesh mesh = mesh(cell, airAround(), 0);

        int up = Direction.UP.get3DDataValue();
        assertEquals(VARIED_ROW, mesh.getGroupCount(up));
        for (int index = mesh.getGroupStart(up); index < mesh.getGroupStart(up) + mesh.getGroupCount(up); index++) {
            long quad = mesh.getQuad(index);
            assertEquals(1, Quad.widthVoxels(quad));
            assertEquals(VARIED_MODEL + Quad.x(quad) % 2, Quad.modelId(quad));
        }
    }

    @Test
    void aPositionalStateOfOneModelEverywhereStillMerges() {
        defineVaried((blockX, blockY, blockZ) -> VARIED_MODEL);
        Cell cell = blank();
        for (int x = 0; x < VARIED_ROW; x++) {
            cell.trySet(x, 0, 0, block(VARIED));
        }

        CellMesh mesh = mesh(cell, airAround(), 0);

        long top = mesh.getQuad(mesh.getGroupStart(Direction.UP.get3DDataValue()));
        assertEquals(1, mesh.getGroupCount(Direction.UP.get3DDataValue()));
        assertEquals(VARIED_ROW, Quad.widthVoxels(top));
    }

    @Test
    void aCoarseLevelPicksThePositionalModelOfTheVoxelsOriginBlock() {
        defineVaried((blockX, blockY, blockZ) -> blockX == 2 && blockY == MIN_BLOCK_Y + 2 && blockZ == 4
                ? VARIED_MODEL + 1
                : VARIED_MODEL);
        Cell cell = blank();
        cell.trySet(1, 1, 2, block(VARIED));

        CellMesh mesh = mesh(cell, airAround(), COARSE_LEVEL);

        assertEquals(QuadGroups.DIRECTIONAL_COUNT, mesh.getQuadCount());
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            assertEquals(VARIED_MODEL + 1, Quad.modelId(mesh.getQuad(index)));
        }
    }

    private void defineVaried(FakeModels.PositionalIds ids) {
        defineBlocks();
        int solid = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0);
        models.positional(VARIED, ids);
        models.describe(VARIED_MODEL, solid);
        models.describe(VARIED_MODEL + 1, solid);
        opacities.put(VARIED, StateTable.FULL_OPACITY);
    }

    private static void assertBladesOffset(CellMesh mesh, int x, int y, int z, Vec3 expected) {
        for (int blade = 0; blade < Quad.BLADE_COUNT; blade++) {
            int offset = mesh.getPlacement(bladeAt(mesh, blade, x, y, z));
            assertEquals(expected.x, QuadOffset.x(offset), OFFSET_TOLERANCE, "x of blade " + blade);
            assertEquals(expected.y, QuadOffset.y(offset), OFFSET_TOLERANCE, "y of blade " + blade);
            assertEquals(expected.z, QuadOffset.z(offset), OFFSET_TOLERANCE, "z of blade " + blade);
        }
    }

    private static long bladeAt(CellMesh mesh, int blade, int x, int y, int z) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == Quad.bladeFace(blade) && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z) {
                return quad;
            }
        }

        throw new AssertionError("No blade " + blade + " at " + x + ", " + y + ", " + z);
    }

    private void defineBlocks() {
        int solid = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0);
        int clear = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0, 0);
        int glowing = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, ModelMetadata.MAX_EMISSION, 0);
        int translucent = ModelMetadata.pack(
                FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0, ModelMetadata.TRANSLUCENT);

        models.define(STONE, STONE_MODEL, solid);
        models.define(GLASS, GLASS_MODEL, clear);
        models.define(LAVA, LAVA_MODEL, glowing);
        models.define(TINT_A, TINT_A_MODEL, translucent);
        models.define(TINT_B, TINT_B_MODEL, translucent);
        models.define(WATER, WATER_MODEL, translucent);
        models.define(FLOWING_WATER, FLOWING_WATER_MODEL, translucent);
        models.define(WATERLOGGED, WATERLOGGED_MODEL, clear);
        models.define(WET_LEAVES, WET_LEAVES_MODEL, solid);
        models.define(GRASS, GRASS_MODEL, ModelMetadata.pack(
                FaceMask.NONE, FaceMask.NONE, FaceMask.NONE, 0, ModelMetadata.BLADED));
        models.define(HEADED, HEADED_MODEL, ModelMetadata.pack(FaceMask.EAST | FaceMask.WEST, FaceMask.NONE,
                FaceMask.NONE, 0, ModelMetadata.BLADED | ModelMetadata.SLOPED));
        models.define(OPAQUE_LEAVES, OPAQUE_LEAVES_MODEL, solid);
        models.define(CUTOUT_LEAVES, CUTOUT_LEAVES_MODEL, clear);
        models.define(GRASS_BLOCK, GRASS_BLOCK_MODEL, solid);
        models.tint(GRASS_BLOCK_MODEL, GRASS_ROW);
        models.defineFluid(WATERLOGGED, WATER_MODEL, translucent);
        models.defineFluid(WET_LEAVES, WATER_MODEL, translucent);
        models.submerge(WATER_MODEL, SUBMERGED_WATER_MODEL);
        models.submerge(FLOWING_WATER_MODEL, SUBMERGED_WATER_MODEL);

        opacities.put(STONE, StateTable.FULL_OPACITY);
        opacities.put(LAVA, StateTable.FULL_OPACITY);
        opacities.put(WET_LEAVES, StateTable.FULL_OPACITY);
        opacities.put(OPAQUE_LEAVES, StateTable.FULL_OPACITY);
        opacities.put(CUTOUT_LEAVES, StateTable.FULL_OPACITY);
        opacities.put(GRASS_BLOCK, StateTable.FULL_OPACITY);
    }

    private void defineSnow() {
        defineBlocks();
        models.define(SNOW, SNOW_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.DOWN, FaceMask.ALL & ~FaceMask.UP, 0, 0));
        models.partialHeight(SNOW_MODEL);
    }

    private void defineLava() {
        defineBlocks();
        int surface = ModelMetadata.pack(FaceMask.ALL, FaceMask.DOWN, FaceMask.ALL & ~FaceMask.UP,
                ModelMetadata.MAX_EMISSION, ModelMetadata.FLUID);
        int submerged = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, ModelMetadata.MAX_EMISSION,
                ModelMetadata.FLUID);

        models.define(SOURCE_LAVA, SOURCE_LAVA_MODEL, surface);
        models.define(FLOWING_LAVA, FLOWING_LAVA_MODEL, surface);
        models.submerge(SOURCE_LAVA_MODEL, SUBMERGED_LAVA_MODEL);
        models.submerge(FLOWING_LAVA_MODEL, SUBMERGED_LAVA_MODEL);
        models.describe(SUBMERGED_LAVA_MODEL, submerged);

        opacities.put(SOURCE_LAVA, SEE_THROUGH_DAMPENING);
        opacities.put(FLOWING_LAVA, SEE_THROUGH_DAMPENING);
        models.holds(SOURCE_LAVA, LAVA_FLUID, SOURCE_HEIGHT_VOXELS);
        models.holds(FLOWING_LAVA, LAVA_FLUID, FLOWING_HEIGHT_VOXELS);
        models.makeSolid(STONE);
    }

    private void defineSea() {
        defineBlocks();
        int surface = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL & ~FaceMask.UP, 0,
                ModelMetadata.FLUID | ModelMetadata.TRANSLUCENT);
        int submerged = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0,
                ModelMetadata.FLUID | ModelMetadata.TRANSLUCENT);

        models.define(SEA, SEA_MODEL, surface);
        models.submerge(SEA_MODEL, SEA_SUBMERGED_MODEL);
        models.describe(SEA_SUBMERGED_MODEL, submerged);
        models.partialHeight(SEA_MODEL);

        opacities.put(SEA, SEE_THROUGH_DAMPENING);
        models.holds(SEA, SEA_FLUID, SOURCE_HEIGHT_VOXELS);
        models.makeSolid(STONE);
    }

    private void defineIce() {
        defineSea();
        int translucent = ModelMetadata.pack(
                FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0, ModelMetadata.TRANSLUCENT);

        models.define(LAYERED_ICE, ICE_MODEL, translucent);
        models.defineFluid(LAYERED_ICE, SEA_MODEL, models.getMetadata(SEA_MODEL));
        models.layer(LAYERED_ICE, ICE_BLOCKS);
        models.holds(LAYERED_ICE, SEA_FLUID, SOURCE_HEIGHT_VOXELS);
        opacities.put(LAYERED_ICE, SEE_THROUGH_DAMPENING);
    }

    private static int placementOf(CellMesh mesh, Direction face, int x, int y, int z, int modelId) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                return mesh.getPlacement(quad);
            }
        }

        throw new AssertionError("No " + face + " quad of model " + modelId + " at " + x + ", " + y + ", " + z);
    }

    private static int cornersOf(CellMesh mesh, Direction face, int x, int y, int z) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y && Quad.z(quad) == z) {
                return mesh.getPlacement(quad);
            }
        }

        throw new AssertionError("No " + face + " quad at " + x + ", " + y + ", " + z);
    }

    private CellMesh mesh(Cell center, Map<Direction, Cell> around, ColumnCoverage coverage) {
        long key = CellKey.pack(0, 0, 0, 0);
        MeshScratch scratch = new MeshScratch();
        scratch.getVoxels().load(center);
        around.forEach((face, cell) -> scratch.getVoxels()
                .loadRegion(face.getStepX(), face.getStepY(), face.getStepZ(), cell));
        scratch.getVoxels().loadCoverage(coverage, key);
        scratch.getVoxels().loadBelow(around.get(Direction.DOWN));
        scratch.begin(FRAME, key, tints, NO_BLEND);

        return new CellMesher(scratch, models, QuadLight.UNDER_SKY)
                .mesh(key, center.getOccupancy(), opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH,
                        () -> bakeRequestCount++);
    }

    private static ColumnCoverage coverage(long... chunks) {
        ColumnCoverage coverage = new ColumnCoverage(DetailLevel.MIN, (chunk, lowestLevel) -> { });
        for (long chunk : chunks) {
            coverage.load(chunk, DetailLevel.MIN, true);
        }

        return coverage;
    }

    private CellMesh mesh(Cell center, Map<Direction, Cell> around, int level) {
        MeshScratch scratch = new MeshScratch();
        scratch.getVoxels().load(center);
        around.forEach((face, cell) -> scratch.getVoxels()
                .loadRegion(face.getStepX(), face.getStepY(), face.getStepZ(), cell));
        long key = CellKey.pack(level, 0, 0, 0);
        scratch.begin(FRAME, key, tints, NO_BLEND);

        return new CellMesher(scratch, models, QuadLight.UNDER_SKY)
                .mesh(key, center.getOccupancy(), opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH,
                        () -> bakeRequestCount++);
    }

    private static Cell blank() {
        return Cell.blank(CellKey.pack(0, 0, 0, 0));
    }

    private static long block(int stateId) {
        return VoxelEntry.pack(stateId, BIOME, VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT));
    }

    private long tinted(int biome) {
        tints.define(GRASS_ROW, biome, biome);
        return VoxelEntry.pack(GRASS_BLOCK, biome, VoxelEntry.light(FULL_SKY, NO_BLOCK_LIGHT));
    }

    private static Cell gappedLeaves(int stateId) {
        Cell cell = blank();
        cell.trySet(4, 4, 4, VoxelEntry.withGaps(block(stateId), 0, 1));
        cell.trySet(5, 4, 4, VoxelEntry.withGaps(block(stateId), 0, 1));
        cell.trySet(8, 4, 8, VoxelEntry.withGaps(block(stateId), 1, 0));
        cell.trySet(8, 5, 8, VoxelEntry.withGaps(block(stateId), 0, 1));
        return cell;
    }

    private static Cell cube(int stateId) {
        Cell cell = blank();
        for (int y = 0; y < CUBE_SIDE_BLOCKS; y++) {
            for (int z = 0; z < CUBE_SIDE_BLOCKS; z++) {
                for (int x = 0; x < CUBE_SIDE_BLOCKS; x++) {
                    cell.trySet(x, y, z, block(stateId));
                }
            }
        }

        return cell;
    }

    private static Cell floor() {
        Cell cell = blank();
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                cell.trySet(x, 0, z, block(STONE));
            }
        }

        return cell;
    }

    private static Cell litFloor() {
        Cell cell = floor();
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                int sky = GRADIENT_BASE + x % GRADIENT_SPAN_BLOCKS;
                cell.trySet(x, 1, z, VoxelEntry.pack(AIR, BIOME, VoxelEntry.light(sky, NO_BLOCK_LIGHT)));
            }
        }

        return cell;
    }

    private static Map<Direction, Cell> airAround() {
        Map<Direction, Cell> around = new HashMap<>();
        for (Direction face : Direction.values()) {
            around.put(face, blank());
        }

        return around;
    }

    private static Map<Direction, Cell> ground() {
        Map<Direction, Cell> around = airAround();
        Cell below = blank();
        for (int z = 0; z < SIDE_VOXELS; z++) {
            for (int x = 0; x < SIDE_VOXELS; x++) {
                below.trySet(x, LAST, z, block(STONE));
            }
        }

        around.put(Direction.DOWN, below);
        around.put(Direction.WEST, sideFloor(LAST, true));
        around.put(Direction.EAST, sideFloor(0, true));
        around.put(Direction.NORTH, sideFloor(LAST, false));
        around.put(Direction.SOUTH, sideFloor(0, false));
        return around;
    }

    private static Cell sideFloor(int at, boolean isAlongX) {
        Cell cell = blank();
        for (int other = 0; other < SIDE_VOXELS; other++) {
            if (isAlongX) {
                cell.trySet(at, 0, other, block(STONE));
            } else {
                cell.trySet(other, 0, at, block(STONE));
            }
        }

        return cell;
    }

    private static boolean hasBlade(CellMesh mesh, int blade, int x, int y, int z, int modelId) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == Quad.bladeFace(blade) && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                return true;
            }
        }

        return false;
    }

    private static boolean has(CellMesh mesh, Direction face, int x, int y, int z, int modelId) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                return true;
            }
        }

        return false;
    }

    private static int indexOf(CellMesh mesh, Direction face, int x, int y, int z, int modelId) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                return index;
            }
        }

        return NO_QUAD;
    }

    private static int groupOf(CellMesh mesh, Direction face, int x, int y, int z, int modelId) {
        for (int group = 0; group < QuadGroups.COUNT; group++) {
            int start = mesh.getGroupStart(group);
            for (int index = start; index < start + mesh.getGroupCount(group); index++) {
                long quad = mesh.getQuad(index);
                if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                        && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                    return group;
                }
            }
        }

        return NO_QUAD;
    }

    private static int lightAt(CellMesh mesh, Direction face, int x, int y, int z, int modelId) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z && Quad.modelId(quad) == modelId) {
                return Quad.light(quad);
            }
        }

        return NO_QUAD;
    }

    private static boolean isAbsent(CellMesh mesh, Direction face, int x, int y, int z) {
        for (int index = 0; index < mesh.getQuadCount(); index++) {
            long quad = mesh.getQuad(index);
            if (Quad.face(quad) == face.get3DDataValue() && Quad.x(quad) == x && Quad.y(quad) == y
                    && Quad.z(quad) == z) {
                return false;
            }
        }

        return true;
    }
}
