package com.eminus.mesh.pass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.rig.FakeLayers;
import com.eminus.cell.rig.NoBurial;
import com.eminus.cell.state.BuriedVoxels;
import com.eminus.cell.state.StateLayers;
import com.eminus.cell.state.StateOpacity;
import com.eminus.ingest.merge.CellMerger;
import com.eminus.ingest.pyramid.PyramidDownsampler;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.mesh.model.StateShade;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.rig.FakeModels;
import com.eminus.mesh.rig.FakeTints;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.store.FakeCellStore;
import com.eminus.work.WorkerHarness;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CellMesherBurialTest {
    private static final int WORKER_THREAD_COUNT = 1;
    private static final int LOWEST_STORED_LEVEL = 0;
    private static final int MIN_BLOCK_Y = -64;
    private static final int STONE = 1;
    private static final int ORE = 2;
    private static final int GRANITE = 3;
    private static final int GLOW = 4;
    private static final int MODEL_OFFSET = 10;
    private static final int FULL = 15;
    private static final int CLEAR = 0;
    private static final int BIOME = 3;
    private static final int NO_BLOCK_LIGHT = 0;
    private static final int NO_BLEND = 0;
    private static final int SIDE = SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final int GROUND_TOP = 9;
    private static final int CAVE_LOW = 6;
    private static final int CAVE_HIGH = 9;
    private static final int CAVE_FLOOR = 4;
    private static final int CAVE_ROOF = 6;
    private static final int GRANITE_EVERY = 3;
    private static final CellFrame FRAME = new CellFrame(MIN_BLOCK_Y);
    private static final StateOpacity OPACITY = state -> state == VoxelEntry.AIR_STATE_ID ? CLEAR : FULL;
    private static final StateLayers LAYERS = new FakeLayers(state -> false);
    private static final BuriedVoxels RULE = new BuriedVoxels(level -> OPACITY, LAYERS, STONE);

    private final FakeModels models = new FakeModels();
    private final FakeTints tints = new FakeTints();
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final SectionPyramid pyramid = new SectionPyramid();

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @AfterEach
    void stopTheHarness() {
        harness.close();
    }

    @Test
    void aCellMeshesToTheSameQuadsWithAndWithoutTheReplacementOnEveryLevel() {
        defineModels();
        buildCaveUnderGround();
        CellCache buried = mergedWith(RULE);
        CellCache kept = mergedWith(NoBurial.RULE);
        assertEquals(GLOW, VoxelEntry.state(read(buried, DetailLevel.MIN).get(CAVE_LOW - 1, CAVE_FLOOR, CAVE_LOW - 1)));
        assertTrue(countReplaced(read(buried, DetailLevel.MIN)) > 0);

        for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
            CellMesh withReplacement = mesh(read(buried, level));
            CellMesh withoutReplacement = mesh(read(kept, level));

            assertArrayEquals(withoutReplacement.quads(), withReplacement.quads(), "quads on level " + level);
            assertArrayEquals(withoutReplacement.occlusion(), withReplacement.occlusion(), "words on level " + level);
            assertArrayEquals(withoutReplacement.colors(), withReplacement.colors(), "colors on level " + level);
            assertArrayEquals(withoutReplacement.groupCount(), withReplacement.groupCount(), "groups on level " + level);
        }
    }

    private void defineModels() {
        int metadata = ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, ModelMetadata.SMOOTH);
        for (int state : new int[] {STONE, ORE, GRANITE, GLOW}) {
            models.define(state, state + MODEL_OFFSET, metadata);
            models.makeSolid(state);
            models.shadeAs(state, StateShade.DARK | StateShade.FULL_COLLISION);
        }

        models.shadeAs(GLOW, StateShade.FULL_COLLISION);
    }

    private void buildCaveUnderGround() {
        long[] finest = pyramid.getLevel(DetailLevel.MIN);
        for (int y = 0; y < SIDE; y++) {
            for (int z = 0; z < SIDE; z++) {
                for (int x = 0; x < SIDE; x++) {
                    finest[SectionPyramid.indexAt(SIDE, x, y, z)] = groundAt(x, y, z);
                }
            }
        }

        finest[SectionPyramid.indexAt(SIDE, CAVE_LOW - 1, CAVE_FLOOR, CAVE_LOW - 1)] = entry(GLOW);
        PyramidDownsampler.build(pyramid, OPACITY, LAYERS);
    }

    private static long groundAt(int x, int y, int z) {
        boolean isCave = x >= CAVE_LOW && x <= CAVE_HIGH && z >= CAVE_LOW && z <= CAVE_HIGH
                && y >= CAVE_FLOOR && y <= CAVE_ROOF;
        if (y > GROUND_TOP || isCave) {
            return VoxelEntry.AIR;
        }

        return entry((x + z) % GRANITE_EVERY == 0 ? GRANITE : ORE);
    }

    private CellCache mergedWith(BuriedVoxels rule) {
        CellCache cells = new CellCache(new FakeCellStore(), handle -> { }, new AtomicLong()::get);
        CellMerger merger = new CellMerger(cells, FRAME, LOWEST_STORED_LEVEL, rule,
                (handle, faceMask, edgeMask, occupancy, sequence) -> cells.release(handle));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));
        return cells;
    }

    private Cell read(CellCache cells, int level) {
        return harness.call(() -> {
            CellHandle handle = cells.open(FRAME.keyAt(level, 0, 0, 0));
            try {
                return handle.withCell(cell -> cell);
            } finally {
                cells.release(handle);
            }
        });
    }

    private static int countReplaced(Cell cell) {
        int replaced = 0;
        for (int y = 0; y < DetailLevel.VOXELS_PER_SIDE; y++) {
            for (int z = 0; z < DetailLevel.VOXELS_PER_SIDE; z++) {
                for (int x = 0; x < DetailLevel.VOXELS_PER_SIDE; x++) {
                    replaced += VoxelEntry.state(cell.get(x, y, z)) == STONE ? 1 : 0;
                }
            }
        }

        return replaced;
    }

    private CellMesh mesh(Cell cell) {
        MeshScratch scratch = new MeshScratch();
        scratch.getVoxels().load(cell);
        for (Direction face : Direction.values()) {
            scratch.getVoxels().loadRegion(face.getStepX(), face.getStepY(), face.getStepZ(),
                    Cell.blank(cell.getKey()));
        }

        scratch.begin(FRAME, cell.getKey(), tints, NO_BLEND);
        CellMesh mesh = new CellMesher(scratch, models, QuadLight.UNDER_SKY).mesh(cell.getKey(), cell.getOccupancy(),
                OPACITY, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, () -> { });
        assertNotNull(mesh);
        return mesh;
    }

    private static long entry(int state) {
        return VoxelEntry.pack(state, BIOME, VoxelEntry.light(0, NO_BLOCK_LIGHT));
    }
}
