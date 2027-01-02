package com.eminus.ingest.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.EdgeMask;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellAccess;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.rig.FakeLayers;
import com.eminus.cell.rig.NoBurial;
import com.eminus.cell.state.StateLayers;
import com.eminus.cell.state.StateOpacity;
import com.eminus.ingest.pyramid.PyramidDownsampler;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.store.FakeCellStore;
import com.eminus.work.WorkerHarness;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class CellMergerTest {
    private static final int WORKER_THREAD_COUNT = 1;
    private static final int LOWEST_STORED_LEVEL = 0;
    private static final int MIN_BLOCK_Y = -64;
    private static final int STONE = 1;
    private static final int INTERIOR = 5;
    private static final int STORED_BIOME = 7;
    private static final int SHADE = 7;
    private static final int COARSE_LOWEST_STORED_LEVEL = 1;
    private static final String LEVELS_FIELD = "levels";

    private static final int[] OPACITY = {0, 15};
    private static final StateOpacity OPACITIES = state -> OPACITY[state];
    private static final StateLayers LAYERS = new FakeLayers(state -> false);

    private final AtomicLong clock = new AtomicLong();
    private final FakeCellStore store = new FakeCellStore();
    private final List<CellHandle> saved = Collections.synchronizedList(new ArrayList<>());
    private final CountingCells cells = new CountingCells(new CellCache(store, saved::add, clock::get));
    private final List<Change> changes = Collections.synchronizedList(new ArrayList<>());
    private final CellFrame frame = new CellFrame(MIN_BLOCK_Y);
    private final CellMerger merger = new CellMerger(cells, frame, LOWEST_STORED_LEVEL, NoBurial.RULE, this::record);
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final SectionPyramid pyramid = new SectionPyramid();

    @AfterEach
    void stopTheHarness() {
        harness.close();
    }

    @Test
    void aFirstMergeReachesEveryLevelFromTheLowestStoredOne() {
        buildFrom(entry(STONE));

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(DetailLevel.COUNT, cells.getOpenCount());
        assertEquals(DetailLevel.COUNT, changes.size());
    }

    @Test
    void anUnchangedLevelStopsTheClimb() {
        buildFrom(entry(STONE));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));
        int opened = cells.getOpenCount();
        changes.clear();

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(1, cells.getOpenCount() - opened);
        assertTrue(changes.isEmpty());
    }

    @Test
    void aMergeOfEveryLevelRewritesACoarserLevelUnderAnUnchangedLevelZero() {
        buildFrom(entry(STONE));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));
        int coarser = DetailLevel.MIN + 1;
        long merged = harness.call(() -> swapCornerVoxel(coarser, VoxelEntry.AIR));
        changes.clear();

        harness.run(() -> merger.mergeEveryLevel(pyramid, 0, 0, 0));

        assertEquals(1, changes.size());
        assertEquals(merged, harness.call(() -> swapCornerVoxel(coarser, merged)));
    }

    @Test
    void aChangeOnTheCellBoundarySetsThatFacesBit() {
        buildFrom(VoxelEntry.AIR);
        set(0, 0, 0, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(FaceMask.DOWN | FaceMask.NORTH | FaceMask.WEST, changes.get(0).faceMask());
    }

    @Test
    void aChangeOnTheCellCornerReachesTheCellsAcrossItsEdges() {
        buildFrom(VoxelEntry.AIR);
        set(0, 0, 0, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(EdgeMask.bit(-1, 0, -1) | EdgeMask.bit(-1, -1, 0) | EdgeMask.bit(0, -1, -1)
                | EdgeMask.bit(-1, -1, -1), changes.get(0).edgeMask());
    }

    @Test
    void anInteriorChangeSetsNoFace() {
        buildFrom(VoxelEntry.AIR);
        set(INTERIOR, INTERIOR, INTERIOR, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(FaceMask.NONE, changes.get(0).faceMask());
        assertEquals(EdgeMask.NONE, changes.get(0).edgeMask());
    }

    @Test
    void theChangedCellArrivesDirtyAndNoLongerEmpty() {
        buildFrom(VoxelEntry.AIR);
        set(INTERIOR, INTERIOR, INTERIOR, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        Change change = changes.get(0);
        assertTrue(change.isDirty());
        assertFalse(change.isEmpty());
    }

    @Test
    void theChangeCarriesTheOccupancyItWroteUnderARisingSequence() {
        buildFrom(VoxelEntry.AIR);
        set(0, 0, 0, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));
        Change filled = changes.get(0);
        changes.clear();
        set(0, 0, 0, VoxelEntry.AIR);
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);

        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        Change emptied = changes.get(0);
        assertEquals(1, filled.occupancy());
        assertEquals(0, emptied.occupancy());
        assertTrue(emptied.sequence() > filled.sequence());
    }

    @Test
    void aKeptBiomeTakesTheStoredOneOnEveryLevel() {
        buildFrom(VoxelEntry.pack(STONE, STORED_BIOME, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0)));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));
        changes.clear();

        buildFrom(VoxelEntry.pack(VoxelEntry.AIR_STATE_ID, VoxelEntry.KEPT_BIOME,
                VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0)));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertEquals(DetailLevel.COUNT, changes.size());
        int[] biomes = new int[DetailLevel.COUNT];
        harness.run(() -> {
            for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
                CellHandle handle = cells.open(frame.keyAt(level, 0, 0, 0));
                int voxelX = CellFrame.voxelX(0, level);
                int voxelY = frame.voxelY(0, level);
                int voxelZ = CellFrame.voxelZ(0, level);
                biomes[level] = handle.withCell(cell -> VoxelEntry.biome(cell.get(voxelX, voxelY, voxelZ)));
                cells.release(handle);
            }
        });

        for (int biome : biomes) {
            assertEquals(STORED_BIOME, biome);
        }
    }

    @Test
    void aNeverWrittenSectionHoldsOnlyOpenSky() {
        assertFalse(isStoringBeyondOpenSky(merger, 0, 0, 0));
    }

    @Test
    void aStoredBlockIsBeyondOpenSky() {
        buildFrom(VoxelEntry.AIR);
        set(INTERIOR, INTERIOR, INTERIOR, entry(STONE));
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertTrue(isStoringBeyondOpenSky(merger, 0, 0, 0));
    }

    @Test
    void storedShadeIsBeyondOpenSky() {
        buildFrom(VoxelEntry.pack(VoxelEntry.AIR_STATE_ID, STORED_BIOME, VoxelEntry.light(SHADE, 0)));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertTrue(isStoringBeyondOpenSky(merger, 0, 0, 0));
    }

    @Test
    void aStoredBiomeUnderFullSkyIsStillOpenSky() {
        buildFrom(VoxelEntry.pack(VoxelEntry.AIR_STATE_ID, STORED_BIOME, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0)));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertFalse(isStoringBeyondOpenSky(merger, 0, 0, 0));
    }

    @Test
    void aBlockInAnotherSectionOfTheSameCellLeavesThisOneOpenSky() {
        buildFrom(entry(STONE));
        harness.run(() -> merger.merge(pyramid, 0, 0, 0));

        assertFalse(isStoringBeyondOpenSky(merger, 1, 0, 0));
    }

    @Test
    void aCoarserLowestStoredLevelReadsOnlyItsSectionsVoxels() {
        CellMerger coarse = new CellMerger(cells, frame, COARSE_LOWEST_STORED_LEVEL, NoBurial.RULE, this::record);
        buildFrom(entry(STONE));
        harness.run(() -> coarse.merge(pyramid, 0, 0, 0));

        assertTrue(isStoringBeyondOpenSky(coarse, 0, 0, 0));
        assertFalse(isStoringBeyondOpenSky(coarse, 1, 0, 0));
    }

    @Test
    void aWriteThatThrowsLeavesNoCellHeld() throws ReflectiveOperationException {
        buildFrom(entry(STONE));
        Field levels = SectionPyramid.class.getDeclaredField(LEVELS_FIELD);
        levels.setAccessible(true);
        ((long[][]) levels.get(pyramid))[LOWEST_STORED_LEVEL] = new long[0];

        assertThrows(ArrayIndexOutOfBoundsException.class, () -> harness.run(() -> merger.merge(pyramid, 0, 0, 0)));

        assertEquals(0, cells.getLiveCount());
        assertTrue(changes.isEmpty());
    }

    private boolean isStoringBeyondOpenSky(CellMerger with, int sectionX, int sectionY, int sectionZ) {
        AtomicBoolean answer = new AtomicBoolean();
        harness.run(() -> answer.set(with.isStoringBeyondOpenSky(sectionX, sectionY, sectionZ)));
        return answer.get();
    }

    private void record(CellHandle handle, int faceMask, int edgeMask, int occupancy, long sequence) {
        changes.add(new Change(faceMask, edgeMask, handle.isDirty(), handle.withCell(cell -> cell.isEmpty()), occupancy,
                sequence));
        cells.release(handle);
    }

    private long swapCornerVoxel(int level, long entry) {
        CellHandle handle = cells.open(frame.keyAt(level, 0, 0, 0));
        int voxelX = CellFrame.voxelX(0, level);
        int voxelY = frame.voxelY(0, level);
        int voxelZ = CellFrame.voxelZ(0, level);
        try {
            return handle.withCell(cell -> {
                long held = cell.get(voxelX, voxelY, voxelZ);
                cell.trySet(voxelX, voxelY, voxelZ, entry);
                return held;
            });
        } finally {
            cells.release(handle);
        }
    }

    private void buildFrom(long entry) {
        Arrays.fill(pyramid.getLevel(DetailLevel.MIN), entry);
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);
    }

    private void set(int x, int y, int z, long entry) {
        pyramid.getLevel(DetailLevel.MIN)[SectionPyramid.indexAt(SectionPyramid.SECTION_SIDE_BLOCKS, x, y, z)] = entry;
    }

    private static long entry(int state) {
        return VoxelEntry.pack(state, 0, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0));
    }

    private record Change(int faceMask, int edgeMask, boolean isDirty, boolean isEmpty, int occupancy, long sequence) {
    }

    private static final class CountingCells implements CellAccess {
        private final CellCache cache;
        private final AtomicInteger opens = new AtomicInteger();

        private CountingCells(CellCache cache) {
            this.cache = cache;
        }

        @Override
        public CellHandle open(long key) {
            opens.incrementAndGet();
            return cache.open(key);
        }

        @Override
        public void release(CellHandle handle) {
            cache.release(handle);
        }

        private int getOpenCount() {
            return opens.get();
        }

        private int getLiveCount() {
            return cache.liveCount();
        }
    }
}
