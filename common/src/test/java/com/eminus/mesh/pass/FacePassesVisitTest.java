package com.eminus.mesh.pass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.StateOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.mesh.model.MeshModels;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.rig.FakeModels;
import com.eminus.mesh.rig.FakeTints;
import com.eminus.mesh.voxel.CellVoxels;
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import it.unimi.dsi.fastutil.HashCommon;

class FacePassesVisitTest {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int LAST = SIDE_VOXELS - 1;
    private static final int NO_BLEND = 0;
    private static final int BIOME = 3;
    private static final int FULL_SKY = 15;
    private static final int DAMPENING = 1;
    private static final int COORDINATE_BITS = 8;
    private static final int HASH_FACTOR = 31;
    private static final CellFrame FRAME = new CellFrame(0);

    private static final int STONE = 1;
    private static final int GLASS = 2;
    private static final int WATER = 3;
    private static final int WATERLOGGED = 4;
    private static final int WET_LEAVES = 5;
    private static final int GRASS = 6;
    private static final int SNOW = 7;
    private static final int VARIED = 8;
    private static final int WATER_FLUID = 0;
    private static final float WATER_HEIGHT_VOXELS = 0.875F;

    private static final int MODEL_OFFSET = 10;
    private static final int WATER_MODEL = WATER + MODEL_OFFSET;
    private static final int SUBMERGED_WATER_MODEL = 30;
    private static final int VARIED_MODEL = 31;

    private static final int GROUND_VOXELS = 12;
    private static final int GROUND_SPREAD_VOXELS = 6;
    private static final int SEA_VOXELS = 20;
    private static final int[] BURIED_AT = {5, 16, 27};

    private enum Scene {
        SOLID_IN_SOLID,
        SOLID_IN_AIR,
        SOLID_IN_GLASS,
        CAVE,
        SURFACE,
        SEA,
        MIXED
    }

    private final FakeModels models = new FakeModels();
    private final FakeTints tints = new FakeTints();
    private final Map<Integer, Integer> asked = new HashMap<>();
    private final StateOpacity opacity = new StateOpacity() {
        @Override
        public int getOpacity(int stateId) {
            return switch (stateId) {
                case STONE, WET_LEAVES, VARIED -> StateTable.FULL_OPACITY;
                case WATER, WATERLOGGED -> DAMPENING;
                default -> StateTable.CLEAR_OPACITY;
            };
        }

        @Override
        public boolean isCover(int stateId) {
            return stateId == SNOW;
        }
    };

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @BeforeEach
    void defineModels() {
        int solid = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0);
        int clear = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0, 0);
        int fluid = ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL & ~FaceMask.UP, 0,
                ModelMetadata.FLUID | ModelMetadata.TRANSLUCENT);
        models.define(STONE, STONE + MODEL_OFFSET, solid);
        models.define(GLASS, GLASS + MODEL_OFFSET, clear);
        models.define(WATER, WATER_MODEL, fluid);
        models.define(WATERLOGGED, WATERLOGGED + MODEL_OFFSET, clear);
        models.define(WET_LEAVES, WET_LEAVES + MODEL_OFFSET, solid);
        models.define(GRASS, GRASS + MODEL_OFFSET,
                ModelMetadata.pack(FaceMask.NONE, FaceMask.NONE, FaceMask.NONE, 0, ModelMetadata.BLADED));
        models.define(SNOW, SNOW + MODEL_OFFSET,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.DOWN, FaceMask.ALL & ~FaceMask.UP, 0, 0));
        models.describe(VARIED_MODEL, solid);
        models.submerge(WATER_MODEL, SUBMERGED_WATER_MODEL);
        models.defineFluid(WATERLOGGED, WATER_MODEL, fluid);
        models.defineFluid(WET_LEAVES, WATER_MODEL, fluid);
        for (int state : new int[] {WATER, WATERLOGGED, WET_LEAVES}) {
            models.water(state, WATER_HEIGHT_VOXELS);
            models.holds(state, WATER_FLUID, WATER_HEIGHT_VOXELS);
        }

        models.makeSolid(STONE);
    }

    @ParameterizedTest
    @CsvSource({
        "SOLID_IN_SOLID, 0, 24:f2fb6671", "SOLID_IN_SOLID, 2, 24:f2fb6671",
        "SOLID_IN_AIR, 0, 24:cba12671", "SOLID_IN_AIR, 2, 24:cba12671",
        "SOLID_IN_GLASS, 0, 24:cba12671", "SOLID_IN_GLASS, 2, 24:cba12671",
        "CAVE, 0, 752:98fd8331", "CAVE, 2, 752:98fd8331",
        "SURFACE, 0, 5540:1fecd71f", "SURFACE, 2, 5284:c9ec670f",
        "SEA, 0, 7595:b7c81bdb", "SEA, 2, 7593:791f88a0",
        "MIXED, 0, 79777:d8a1bde4", "MIXED, 2, 74614:ebd435a4"
    })
    void theMeshStaysTheOneTheWalkOverEveryVoxelBuilt(Scene scene, int level, String expected) {
        CellMesh mesh = mesh(level, scene);

        assertNotNull(mesh);
        assertEquals(expected, fingerprint(mesh));
    }

    @Test
    void aVoxelBuriedOnEveryAxisIsAskedForByTheBladePassAlone() {
        models.positional(VARIED, (blockX, blockY, blockZ) -> {
            asked.merge(position(blockX, blockY, blockZ), 1, Integer::sum);
            return VARIED_MODEL;
        });

        assertNotNull(mesh(DetailLevel.MIN, FacePassesVisitTest::variedInStone, FacePassesVisitTest::stone));

        assertEquals(BURIED_AT.length, asked.size());
        asked.forEach((position, count) -> assertEquals(1, count, "requests at " + Integer.toHexString(position)));
    }

    @Test
    void aVoxelInTheOpenIsAskedForOnce() {
        models.positional(VARIED, (blockX, blockY, blockZ) -> {
            asked.merge(position(blockX, blockY, blockZ), 1, Integer::sum);
            return VARIED_MODEL;
        });

        assertNotNull(mesh(DetailLevel.MIN,
                (x, y, z) -> x == LAST && y == 0 && z == 0 ? block(VARIED) : VoxelEntry.AIR,
                (x, y, z) -> x == 0 && y == 0 && z == 0 ? block(VARIED) : VoxelEntry.AIR));

        assertFalse(asked.isEmpty());
        asked.forEach((position, count) -> assertEquals(1, count, "requests at " + Integer.toHexString(position)));
    }

    @Test
    void oneAttemptAsksForEveryUnbakedModelTheBuriedOnesIncluded() {
        models.positional(VARIED, (blockX, blockY, blockZ) -> {
            asked.merge(position(blockX, blockY, blockZ), 1, Integer::sum);
            return MeshModels.MISSING;
        });

        assertNull(mesh(DetailLevel.MIN,
                (x, y, z) -> x == 0 && y == 0 && z == 0 ? block(VARIED) : variedInStone(x, y, z), (x, y, z) -> VoxelEntry.AIR));

        assertEquals(BURIED_AT.length + 1, asked.size());
        asked.forEach((position, count) -> assertEquals(1, count, "requests at " + Integer.toHexString(position)));
    }

    @FunctionalInterface
    private interface Voxels {
        long at(int x, int y, int z);
    }

    private @Nullable CellMesh mesh(int level, Scene scene) {
        return mesh(level, (x, y, z) -> inside(scene, x, y, z), (x, y, z) -> outside(scene, x, y, z));
    }

    private @Nullable CellMesh mesh(int level, Voxels inside, Voxels outside) {
        long key = CellKey.pack(level, 0, 0, 0);
        MeshScratch scratch = new MeshScratch();
        Cell center = cell(key, 0, 0, 0, inside);
        scratch.getVoxels().load(center);
        for (Direction face : Direction.values()) {
            scratch.getVoxels().loadRegion(face.getStepX(), face.getStepY(), face.getStepZ(),
                    cell(key, face.getStepX(), face.getStepY(), face.getStepZ(), outside));
        }

        scratch.begin(FRAME, key, tints, NO_BLEND);
        return new CellMesher(scratch, models, QuadLight.UNDER_SKY).mesh(key, center.getOccupancy(), opacity,
                MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, () -> { });
    }

    private static Cell cell(long key, int stepX, int stepY, int stepZ, Voxels voxels) {
        Cell cell = Cell.blank(key);
        for (int y = 0; y < SIDE_VOXELS; y++) {
            for (int z = 0; z < SIDE_VOXELS; z++) {
                for (int x = 0; x < SIDE_VOXELS; x++) {
                    if (isHeld(stepX, x) && isHeld(stepY, y) && isHeld(stepZ, z)) {
                        cell.trySet(x, y, z, voxels.at(x + stepX * SIDE_VOXELS, y + stepY * SIDE_VOXELS,
                                z + stepZ * SIDE_VOXELS));
                    }
                }
            }
        }

        return cell;
    }

    private static boolean isHeld(int step, int at) {
        return step == 0 || (step < 0 ? at >= SIDE_VOXELS - CellVoxels.APRON_VOXELS : at < CellVoxels.APRON_VOXELS);
    }

    private static long inside(Scene scene, int x, int y, int z) {
        return switch (scene) {
            case SOLID_IN_SOLID, SOLID_IN_AIR, SOLID_IN_GLASS -> block(STONE);
            case CAVE -> cave(x, y, z);
            case SURFACE -> surface(x, y, z);
            case SEA -> sea(x, y, z);
            case MIXED -> mixed(x, y, z);
        };
    }

    private static long outside(Scene scene, int x, int y, int z) {
        return switch (scene) {
            case SOLID_IN_AIR -> VoxelEntry.AIR;
            case SOLID_IN_GLASS -> block(GLASS);
            default -> inside(scene, x, y, z);
        };
    }

    private static long cave(int x, int y, int z) {
        int dx = x - SIDE_VOXELS / 2;
        int dy = y - SIDE_VOXELS / 3;
        int dz = z - SIDE_VOXELS / 2;
        return dx * dx / 4 + dy * dy + dz * dz < GROUND_VOXELS * GROUND_SPREAD_VOXELS ? VoxelEntry.AIR : block(STONE);
    }

    private static long surface(int x, int y, int z) {
        int ground = GROUND_VOXELS + Math.floorMod(x * x + 3 * z, GROUND_SPREAD_VOXELS);
        if (y < ground) {
            return block(STONE);
        }

        if (y > ground) {
            return VoxelEntry.AIR;
        }

        return switch (pick(x, 0, z, 4)) {
            case 0 -> block(SNOW);
            case 1 -> block(GRASS);
            case 2 -> block(GLASS);
            default -> VoxelEntry.AIR;
        };
    }

    private static long sea(int x, int y, int z) {
        int ground = GROUND_VOXELS + Math.floorMod(x + z, GROUND_SPREAD_VOXELS);
        if (y < ground) {
            return block(STONE);
        }

        if (y > SEA_VOXELS) {
            return VoxelEntry.AIR;
        }

        if (x >= GROUND_SPREAD_VOXELS && x < GROUND_VOXELS && z >= GROUND_SPREAD_VOXELS) {
            return block(WET_LEAVES);
        }

        return block(pick(x, y, z, 5) == 0 ? WATERLOGGED : WATER);
    }

    private static long mixed(int x, int y, int z) {
        return switch (pick(x, y, z, 20)) {
            case 0 -> VoxelEntry.AIR;
            case 1 -> block(GLASS);
            case 2 -> block(WATER);
            case 3 -> block(WATERLOGGED);
            case 4, 5, 6 -> block(WET_LEAVES);
            case 7 -> block(GRASS);
            case 8, 9 -> block(SNOW);
            case 10 -> VoxelEntry.withGaps(block(STONE), 0, 1);
            default -> block(STONE);
        };
    }

    private static long stone(int x, int y, int z) {
        return block(STONE);
    }

    private static long variedInStone(int x, int y, int z) {
        return x == y && y == z && Arrays.binarySearch(BURIED_AT, x) >= 0 ? block(VARIED) : block(STONE);
    }

    private static int pick(int x, int y, int z, int bound) {
        return Math.floorMod(HashCommon.mix(position(x, y, z)), bound);
    }

    private static int position(int x, int y, int z) {
        return ((x + LAST) << (2 * COORDINATE_BITS)) | ((y + LAST) << COORDINATE_BITS) | (z + LAST);
    }

    private static long block(int stateId) {
        return VoxelEntry.pack(stateId, BIOME, VoxelEntry.light(FULL_SKY, 0));
    }

    private static String fingerprint(CellMesh mesh) {
        int hash = Arrays.hashCode(mesh.quads());
        hash = HASH_FACTOR * hash + Arrays.hashCode(mesh.occlusion());
        hash = HASH_FACTOR * hash + Arrays.hashCode(mesh.groupStart());
        hash = HASH_FACTOR * hash + Arrays.hashCode(mesh.groupCount());
        hash = HASH_FACTOR * hash + Arrays.hashCode(mesh.groupSolid());
        hash = HASH_FACTOR * hash + Arrays.hashCode(mesh.colors());
        return mesh.getQuadCount() + ":" + Integer.toHexString(hash);
    }
}
