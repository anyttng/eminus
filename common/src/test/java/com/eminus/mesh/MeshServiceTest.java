package com.eminus.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FaceMask;
import com.eminus.cell.OccupancyMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.state.StateOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.mesh.occlusion.MeshOcclusion;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.pass.MeshBlades;
import com.eminus.mesh.pass.MeshScratch;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.mesh.quad.QuadLight;
import com.eminus.mesh.rig.FakeModels;
import com.eminus.mesh.rig.FakeTints;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.store.CellWrites;
import com.eminus.store.FakeCellStore;
import com.eminus.work.ShutdownMode;
import com.eminus.work.WorkService;
import com.eminus.work.WorkerHarness;
import com.eminus.work.WorkerPool;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class MeshServiceTest {
    private static final int WORKER_THREAD_COUNT = 2;
    private static final int NO_WORKERS = 0;
    private static final int ONE_WORKER = 1;
    private static final long AWAIT_MILLIS = 10_000L;
    private static final long WAITING_SINCE_NANOS = 0L;
    private static final int CUBE_AT = 8;
    private static final String MESH_SERVICE = "mesh";
    private static final int MIN_BLOCK_Y = -64;
    private static final CellFrame FRAME = new CellFrame(MIN_BLOCK_Y);
    private static final String QUEUED_SERVICE = "queued";
    private static final int FACE_CELLS = QuadGroups.DIRECTIONAL_COUNT + 1;
    private static final int DIAGONAL_CELLS = 4;
    private static final int OPENED_CELLS = FACE_CELLS + DIAGONAL_CELLS;
    private static final int CELLS_ABOVE_ONE_CORNER = 3;
    private static final int FIRST_VOXEL = 0;
    private static final int LAST_VOXEL = DetailLevel.VOXELS_PER_SIDE - 1;
    private static final int NO_BLEND = 0;

    private static final int STONE = 1;
    private static final int STONE_MODEL = 7;
    private static final int GLASS = 2;
    private static final int GLASS_MODEL = 8;
    private static final int UNBAKED_BELOW = 3;
    private static final int UNBAKED_ABOVE = 4;
    private static final int FIRST_UNBAKED = 10;
    private static final int FIRST_UNBAKED_MODEL = 20;
    private static final int UNBAKED_STATE_COUNT = 5;
    private static final int UNBAKED_SPACING_VOXELS = 2;
    private static final int BIOME = 2;
    private static final int WATER = 5;
    private static final int WATER_MODEL = 9;
    private static final int WATER_FLUID = 1;
    private static final float SOURCE_HEIGHT_VOXELS = 8.0F / 9.0F;
    private static final int LEVEL = 0;
    private static final int COARSE_LEVEL = 1;
    private static final long KEY = CellKey.pack(LEVEL, 1, 2, 3);
    private static final long COARSE_KEY = CellKey.pack(COARSE_LEVEL, 1, 2, 3);
    private static final int HELD_CHUNK_X = 2;
    private static final int DROPPED_CHUNK_X = 3;
    private static final int KEY_CHUNK_Z = 6;
    private static final String PARTIAL_SERVICE = "partial";
    private static final int URGENT_WEIGHT = 60;
    private static final long FAILED_REQUEST = 7L;

    private final FakeCellStore store = new FakeCellStore();
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final CellCache cache = new CellCache(store, handle -> { }, () -> 0L);
    private final FakeModels models = new FakeModels();
    private final AtomicReference<CellMesh> delivered = new AtomicReference<>();
    private final StateOpacity opacity = stateId -> stateId == STONE ? StateTable.FULL_OPACITY : 0;

    private final WorkService<MeshScratch> work = harness.register(MESH_SERVICE, MeshScratch::new);
    private final MeshService service = new MeshService(work, cache, ColumnCoverage.everything(), FRAME, models,
            new FakeTints(), NO_BLEND, level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, (mesh, request) -> delivered.set(mesh), URGENT_WEIGHT);

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @AfterEach
    void stopTheHarness() {
        harness.close();
    }

    @Test
    void aFinishedMeshReachesTheListenerAndLeavesNoCellHeld() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        seedCube();

        harness.run(() -> service.build(MeshTask.fresh(KEY), new MeshScratch()));

        assertNotNull(delivered.get());
        assertEquals(QuadGroups.DIRECTIONAL_COUNT, delivered.get().getQuadCount());
        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS, cache.parkedCount());
    }

    @Test
    void theMeshCarriesTheGrandchildMaskOfItsCell() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        Cell cell = Cell.blank(COARSE_KEY);
        cell.trySet(CUBE_AT, CUBE_AT, CUBE_AT, lit(STONE));
        CellWrites.write(store, cell);

        harness.run(() -> service.build(MeshTask.fresh(COARSE_KEY), new MeshScratch()));

        assertEquals(1L << OccupancyMask.grandchildOf(CUBE_AT, CUBE_AT, CUBE_AT), delivered.get().grandchildren());
    }

    @Test
    void anUrgentServiceDrawsAtTheUrgentWeightUntilItIsLowered() {
        int base = work.getWeight();

        service.urgent(true);
        assertEquals(URGENT_WEIGHT, work.getWeight());

        service.urgent(false);
        assertEquals(base, work.getWeight());
    }

    @Test
    void aCoarseLevelWithoutBlendOpensOnlyItsFaceNeighbors() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        Cell cell = Cell.blank(COARSE_KEY);
        cell.trySet(CUBE_AT, CUBE_AT, CUBE_AT, lit(STONE));
        CellWrites.write(store, cell);

        harness.run(() -> service.build(MeshTask.fresh(COARSE_KEY), new MeshScratch()));

        assertNotNull(delivered.get());
        assertEquals(FACE_CELLS, cache.parkedCount());
    }

    @Test
    void aFluidOnTheTopEdgeOpensTheCellsAboveTheEdgesItTouches() {
        models.define(WATER, WATER_MODEL, ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0,
                ModelMetadata.TRANSLUCENT | ModelMetadata.FLUID));
        models.holds(WATER, WATER_FLUID, SOURCE_HEIGHT_VOXELS);
        Cell cell = Cell.blank(KEY);
        cell.trySet(FIRST_VOXEL, LAST_VOXEL, FIRST_VOXEL, lit(WATER));
        CellWrites.write(store, cell);

        harness.run(() -> service.build(MeshTask.fresh(KEY), new MeshScratch()));

        assertNotNull(delivered.get());
        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS + CELLS_ABOVE_ONE_CORNER, cache.parkedCount());
    }

    @Test
    void aMeshThatThrowsTellsTheListenerItFailedAndLeavesNoCellHeld() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        models.throwOnMetadata();
        seedCube();
        AtomicReference<long[]> failure = new AtomicReference<>();
        MeshService failing = recordingFailures(failure);

        harness.run(() -> failing.build(MeshTask.carrying(KEY, null, 0, FAILED_REQUEST, MeshTask.LOWEST_PRIORITY, true, WAITING_SINCE_NANOS, false),
                new MeshScratch()));

        assertNull(delivered.get());
        assertArrayEquals(new long[] {KEY, FAILED_REQUEST}, failure.get());
        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS, cache.parkedCount());
    }

    @Test
    void aMeshThatEndsInAnErrorTellsTheListenerItFailedAndLeavesNoCellHeld() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        models.errorOnMetadata();
        seedCube();
        AtomicReference<long[]> failure = new AtomicReference<>();
        MeshService failing = recordingFailures(failure);

        harness.run(() -> failing.build(MeshTask.carrying(KEY, null, 0, FAILED_REQUEST, MeshTask.LOWEST_PRIORITY, true, WAITING_SINCE_NANOS, false),
                new MeshScratch()));

        assertNull(delivered.get());
        assertArrayEquals(new long[] {KEY, FAILED_REQUEST}, failure.get());
        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS, cache.parkedCount());
    }

    @Test
    void aCarriedReferenceIsReleasedByTheBuildTask() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        seedCube();

        harness.run(() -> {
            CellHandle handle = cache.open(KEY);
            service.build(MeshTask.carrying(KEY, handle, 1, MeshTask.NO_REQUEST, MeshTask.LOWEST_PRIORITY, true, WAITING_SINCE_NANOS, false), new MeshScratch());
        });

        assertNotNull(delivered.get());
        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS, cache.parkedCount());
    }

    @Test
    void everyCarriedReferenceIsReleasedByTheBuildTask() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        seedCube();

        harness.run(() -> {
            CellHandle handle = cache.open(KEY);
            cache.open(KEY);
            cache.open(KEY);
            service.build(MeshTask.carrying(KEY, handle, 3, MeshTask.NO_REQUEST, MeshTask.LOWEST_PRIORITY, true, WAITING_SINCE_NANOS, false), new MeshScratch());
        });

        assertEquals(0, cache.liveCount());
        assertEquals(OPENED_CELLS, cache.parkedCount());
    }

    @Test
    void theMeshCarriesTheOccupancyOfItsCell() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        seedCube();

        harness.run(() -> service.build(MeshTask.fresh(KEY), new MeshScratch()));

        assertEquals(OccupancyMask.set(OccupancyMask.EMPTY, OccupancyMask.octantOf(CUBE_AT, CUBE_AT, CUBE_AT)),
                delivered.get().occupancy());
    }

    @Test
    void theMeshMarksACellMissingColumnsItsParentHolds() {
        models.define(STONE, STONE_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
        seedCube();
        ColumnCoverage coverage = new ColumnCoverage(LEVEL, (chunk, lowestLevel) -> { });
        coverage.load(ColumnCoverage.pack(HELD_CHUNK_X, KEY_CHUNK_Z), LEVEL, true);
        coverage.load(ColumnCoverage.pack(DROPPED_CHUNK_X, KEY_CHUNK_Z), COARSE_LEVEL, true);
        MeshService partial = new MeshService(harness.register(PARTIAL_SERVICE, MeshScratch::new), cache, coverage,
                FRAME, models, new FakeTints(), NO_BLEND, level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, (mesh, request) -> delivered.set(mesh), URGENT_WEIGHT);

        harness.run(() -> service.build(MeshTask.fresh(KEY), new MeshScratch()));
        boolean hasMissingColumns = delivered.get().hasMissingColumns();
        harness.run(() -> partial.build(MeshTask.fresh(KEY), new MeshScratch()));

        assertFalse(hasMissingColumns);
        assertTrue(delivered.get().hasMissingColumns());
        assertTrue(delivered.get().summary().hasMissingColumns());
    }

    @Test
    void oneFailedAttemptQueuesOneRetryHoweverManyStatesItWaitsOn() {
        models.define(GLASS, GLASS_MODEL,
                ModelMetadata.pack(FaceMask.ALL, FaceMask.NONE, FaceMask.ALL, 0, 0));
        models.unbake(UNBAKED_BELOW);
        models.unbake(UNBAKED_ABOVE);
        seedGlassBetweenUnbakedStates();

        WorkerPool idle = WorkerPool.start(NO_WORKERS);
        WorkService<MeshScratch> queued = idle.register(QUEUED_SERVICE, 1, WorkService.UNLIMITED, MeshScratch::new);
        MeshService waiting = new MeshService(queued, cache, ColumnCoverage.everything(), FRAME, models,
                new FakeTints(), NO_BLEND, level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, (mesh, request) -> delivered.set(mesh), URGENT_WEIGHT);

        try {
            harness.run(() -> waiting.build(MeshTask.fresh(KEY), new MeshScratch()));

            assertNull(delivered.get());
            assertEquals(2, models.getWaitingCount());

            models.publishBakes();

            assertEquals(1, waiting.getBacklog());
        } finally {
            queued.stop(ShutdownMode.DISCARD);
            idle.shutdown();
        }
    }

    @Test
    void aCellOfUnbakedStatesAsksForEveryModelAndIsBuiltTwice() {
        Cell cell = Cell.blank(KEY);
        for (int state = 0; state < UNBAKED_STATE_COUNT; state++) {
            models.define(FIRST_UNBAKED + state, FIRST_UNBAKED_MODEL + state,
                    ModelMetadata.pack(FaceMask.ALL, FaceMask.ALL, FaceMask.ALL, 0, 0));
            models.unbake(FIRST_UNBAKED + state);
            cell.trySet(CUBE_AT + UNBAKED_SPACING_VOXELS * state, CUBE_AT, CUBE_AT, lit(FIRST_UNBAKED + state));
        }

        CellWrites.write(store, cell);

        WorkerPool idle = WorkerPool.start(NO_WORKERS);
        WorkService<MeshScratch> queued = idle.register(QUEUED_SERVICE, 1, WorkService.UNLIMITED, MeshScratch::new);
        MeshService waiting = new MeshService(queued, cache, ColumnCoverage.everything(), FRAME, models,
                new FakeTints(), NO_BLEND, level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, (mesh, request) -> delivered.set(mesh), URGENT_WEIGHT);

        try {
            harness.run(() -> waiting.build(MeshTask.fresh(KEY), new MeshScratch()));

            assertNull(delivered.get());
            assertEquals(UNBAKED_STATE_COUNT, models.getWaitingCount());

            for (int state = 0; state < UNBAKED_STATE_COUNT; state++) {
                models.bake(FIRST_UNBAKED + state);
            }

            for (int answered = 1; answered < UNBAKED_STATE_COUNT; answered++) {
                models.publishBake();
                assertEquals(0, waiting.getBacklog());
            }

            models.publishBake();
            assertEquals(1, waiting.getBacklog());

            harness.run(() -> waiting.build(MeshTask.fresh(KEY).retry(), new MeshScratch()));

            assertNotNull(delivered.get());
            assertEquals(0, models.getWaitingCount());
        } finally {
            queued.stop(ShutdownMode.DISCARD);
            idle.shutdown();
        }
    }

    @Test
    void aReleaseJobDropsEveryCarriedReference() {
        CellHandle handle = harness.call(() -> {
            CellHandle opened = cache.open(KEY);
            cache.open(KEY);
            return opened;
        });

        service.release(handle, 2);

        awaitNoLiveCells();
        assertEquals(1, cache.parkedCount());
    }

    @Test
    void aDroppedQueueReleasesEveryReferenceItsTasksCarry() {
        WorkerPool idle = WorkerPool.start(NO_WORKERS);
        WorkService<MeshScratch> queued = idle.register(QUEUED_SERVICE, 1, WorkService.UNLIMITED, MeshScratch::new);
        MeshService waiting = new MeshService(queued, cache, ColumnCoverage.everything(), FRAME, models,
                new FakeTints(), NO_BLEND, level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, (mesh, request) -> delivered.set(mesh), URGENT_WEIGHT);
        CellHandle handle = harness.call(() -> {
            CellHandle opened = cache.open(KEY);
            cache.open(KEY);
            return opened;
        });

        try {
            waiting.request(KEY, handle, 2, MeshTask.NO_REQUEST, MeshTask.LOWEST_PRIORITY, true, WAITING_SINCE_NANOS, false);
            waiting.drop();
            idle.resize(ONE_WORKER);

            awaitNoLiveCells();
            assertEquals(0, waiting.getBacklog());
            assertNull(delivered.get());
            assertEquals(1, cache.parkedCount());
        } finally {
            queued.stop(ShutdownMode.DISCARD);
            idle.shutdown();
        }
    }

    private MeshService recordingFailures(AtomicReference<long[]> failure) {
        return new MeshService(work, cache, ColumnCoverage.everything(), FRAME, models, new FakeTints(), NO_BLEND,
                level -> opacity, MeshOcclusion.EVERY_LEVEL, MeshBlades.BOTH, QuadLight.UNDER_SKY, new MeshListener() {
                    @Override
                    public void meshed(CellMesh mesh, long request) {
                        delivered.set(mesh);
                    }

                    @Override
                    public void failed(long key, long request) {
                        failure.set(new long[] {key, request});
                    }
                }, URGENT_WEIGHT);
    }

    private void awaitNoLiveCells() {
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(AWAIT_MILLIS);
        while (cache.liveCount() > 0) {
            if (System.nanoTime() >= deadlineNanos) {
                throw new IllegalStateException("The release job did not run within " + AWAIT_MILLIS + " ms.");
            }

            Thread.onSpinWait();
        }
    }

    private void seedCube() {
        Cell cell = Cell.blank(KEY);
        cell.trySet(CUBE_AT, CUBE_AT, CUBE_AT, VoxelEntry.pack(STONE, BIOME, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0)));
        CellWrites.write(store, cell);
    }

    private void seedGlassBetweenUnbakedStates() {
        Cell cell = Cell.blank(KEY);
        cell.trySet(FIRST_VOXEL, CUBE_AT, CUBE_AT, lit(GLASS));
        cell.trySet(FIRST_VOXEL + 1, CUBE_AT, CUBE_AT, lit(UNBAKED_ABOVE));
        CellWrites.write(store, cell);

        Cell west = Cell.blank(CellKey.neighbor(KEY, Direction.WEST));
        west.trySet(LAST_VOXEL, CUBE_AT, CUBE_AT, lit(UNBAKED_BELOW));
        CellWrites.write(store, west);
    }

    private static long lit(int state) {
        return VoxelEntry.pack(state, BIOME, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0));
    }
}
