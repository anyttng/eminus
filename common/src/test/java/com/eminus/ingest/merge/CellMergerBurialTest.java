package com.eminus.ingest.merge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.cell.rig.FakeLayers;
import com.eminus.cell.state.BuriedVoxels;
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
class CellMergerBurialTest {
    private static final int WORKER_THREAD_COUNT = 1;
    private static final int LOWEST_STORED_LEVEL = 0;
    private static final int MIN_BLOCK_Y = -64;
    private static final int STONE = 1;
    private static final int ORE = 2;
    private static final int GRANITE = 3;
    private static final int FULL = 15;
    private static final int CLEAR = 0;
    private static final int BIOME = 7;
    private static final int SKY = 0;
    private static final int BLOCK = 2;
    private static final int SIDE = SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final int INSIDE = 5;
    private static final int LAST_IN_SECTION = SIDE - 1;
    private static final int TOP_OPEN = SIDE - 1;
    private static final int SEALED_Y = SIDE - 3;
    private static final int COARSER = DetailLevel.MIN + 1;

    private static final StateOpacity OPACITIES = state -> state == VoxelEntry.AIR_STATE_ID ? CLEAR : FULL;
    private static final StateLayers LAYERS = new FakeLayers(state -> false);
    private static final BuriedVoxels RULE = new BuriedVoxels(level -> OPACITIES, LAYERS, STONE);

    private final AtomicLong clock = new AtomicLong();
    private final CellCache cells = new CellCache(new FakeCellStore(), handle -> { }, clock::get);
    private final List<Long> changedKeys = Collections.synchronizedList(new ArrayList<>());
    private final CellFrame frame = new CellFrame(MIN_BLOCK_Y);
    private final CellMerger merger = new CellMerger(cells, frame, LOWEST_STORED_LEVEL, RULE, this::record);
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final SectionPyramid pyramid = new SectionPyramid();

    @AfterEach
    void stopTheHarness() {
        harness.close();
    }

    @Test
    void aSealedOreIsStoredAsTheReplacementWithItsBiomeAndLight() {
        fill(ORE);

        merge(0, 0, 0);

        long stored = read(DetailLevel.MIN, INSIDE, INSIDE, INSIDE);
        assertEquals(STONE, VoxelEntry.state(stored));
        assertEquals(BIOME, VoxelEntry.biome(stored));
        assertEquals(SKY, VoxelEntry.skyLight(stored));
        assertEquals(BLOCK, VoxelEntry.blockLight(stored));
    }

    @Test
    void aCaveWallAndTheVoxelsDiagonalToTheCaveKeepTheirState() {
        fill(ORE);
        set(INSIDE, INSIDE, INSIDE, VoxelEntry.AIR);
        rebuild();

        merge(0, 0, 0);

        assertEquals(ORE, stateAt(INSIDE, INSIDE, INSIDE + 1));
        assertEquals(ORE, stateAt(INSIDE + 1, INSIDE + 1, INSIDE + 1));
        assertEquals(STONE, stateAt(INSIDE + 2, INSIDE + 2, INSIDE + 2));
    }

    @Test
    void aVoxelOnTheCellBorderKeepsItsState() {
        fill(ORE);

        merge(0, 0, 0);

        assertEquals(ORE, stateAt(0, INSIDE, INSIDE));
        assertEquals(STONE, stateAt(1, INSIDE, INSIDE));
    }

    @Test
    void aVoxelBesideASectionNotYetMergedIsBuriedWhenThatSectionArrives() {
        fill(ORE);
        merge(0, 0, 0);
        assertEquals(ORE, stateAt(INSIDE, LAST_IN_SECTION, INSIDE));

        merge(0, 1, 0);

        assertEquals(STONE, stateAt(INSIDE, LAST_IN_SECTION, INSIDE));
    }

    @Test
    void reingestingUnchangedSectionsReportsNoChangeOnAnyLevel() {
        fill(ORE);
        merge(0, 0, 0);
        merge(1, 0, 0);
        merge(0, 1, 0);
        changedKeys.clear();

        merge(0, 0, 0);
        merge(1, 0, 0);
        merge(0, 1, 0);
        harness.run(() -> merger.mergeEveryLevel(pyramid, 0, 0, 0));

        assertTrue(changedKeys.isEmpty(), changedKeys.size() + " changes");
    }

    @Test
    void anOpeningThatUncoversTheNeighborsReplacementQueuesThatSection() {
        fill(ORE);
        merge(0, 0, 0);
        merge(1, 0, 0);
        assertEquals(STONE, stateAt(LAST_IN_SECTION, INSIDE, INSIDE));

        set(0, INSIDE, INSIDE, VoxelEntry.AIR);
        rebuild();
        int requeued = merge(1, 0, 0);

        assertEquals(NeighborSections.bitOf(-1, 0, 0), requeued);
        fill(ORE);
        merge(0, 0, 0);
        assertEquals(ORE, stateAt(LAST_IN_SECTION, INSIDE, INSIDE));
    }

    @Test
    void aChangeOfSealedVoxelsAloneReachesTheCoarserLevel() {
        fill(ORE);
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) {
                set(x, TOP_OPEN, z, VoxelEntry.AIR);
            }
        }

        rebuild();
        merge(0, 0, 0);
        assertEquals(STONE, stateAt(INSIDE, SEALED_Y, INSIDE));
        changedKeys.clear();

        set(INSIDE, SEALED_Y, INSIDE, entry(GRANITE));
        rebuild();
        merge(0, 0, 0);

        assertEquals(List.of(frame.keyAt(COARSER, 0, 0, 0)), changedKeys);
        assertEquals(GRANITE, VoxelEntry.state(read(COARSER, INSIDE / 2, SEALED_Y / 2, INSIDE / 2)));
    }

    private int merge(int sectionX, int sectionY, int sectionZ) {
        return harness.call(() -> merger.merge(pyramid, sectionX, sectionY, sectionZ));
    }

    private int stateAt(int x, int y, int z) {
        return VoxelEntry.state(read(DetailLevel.MIN, x, y, z));
    }

    private long read(int level, int x, int y, int z) {
        return harness.call(() -> {
            CellHandle handle = cells.open(frame.keyAt(level, 0, 0, 0));
            try {
                return handle.withCell(cell -> cell.get(x, y, z));
            } finally {
                cells.release(handle);
            }
        });
    }

    private void record(CellHandle handle, int faceMask, int edgeMask, int occupancy, long sequence) {
        changedKeys.add(handle.getKey());
        cells.release(handle);
    }

    private void fill(int state) {
        Arrays.fill(pyramid.getLevel(DetailLevel.MIN), entry(state));
        rebuild();
    }

    private void rebuild() {
        PyramidDownsampler.build(pyramid, OPACITIES, LAYERS);
    }

    private void set(int x, int y, int z, long entry) {
        pyramid.getLevel(DetailLevel.MIN)[SectionPyramid.indexAt(SIDE, x, y, z)] = entry;
    }

    private static long entry(int state) {
        return VoxelEntry.pack(state, BIOME, VoxelEntry.light(SKY, BLOCK));
    }
}
