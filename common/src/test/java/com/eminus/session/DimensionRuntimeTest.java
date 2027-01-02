package com.eminus.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellHandle;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.ingest.rig.IngestColumns;
import com.eminus.ingest.saved.SavedColumn;
import com.eminus.store.CellStore;
import com.eminus.store.CellWrites;
import com.eminus.store.SqliteCellStore;
import com.eminus.work.WorkService;
import com.eminus.work.WorkerHarness;
import com.eminus.work.WorkerPool;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

@Timeout(30)
class DimensionRuntimeTest {
    private static final String WORLD = "New World";
    private static final String DIMENSION = "minecraft:overworld";
    private static final long SEED = 8675309L;
    private static final int MIN_BLOCK_Y = -64;
    private static final int LOWEST_STORED_LEVEL = 0;
    private static final int WORKER_THREAD_COUNT = 1;
    private static final long NO_GRACE_MILLIS = 0L;
    private static final int RAISED_STORED_LEVEL = 1;
    private static final int COARSER_LEVEL = 1;
    private static final String REFUSE_CELL_WRITES = "CREATE TRIGGER refuse_cells BEFORE INSERT ON cells"
            + " BEGIN SELECT RAISE(ABORT, 'refused'); END";
    private static final String ACCEPT_CELL_WRITES = "DROP TRIGGER refuse_cells";
    private static final int CHUNK_X = 3;
    private static final int CHUNK_Z = -2;
    private static final long KEY = CellKey.pack(0, 7, 0, 9);
    private static final long ENTRY = VoxelEntry.pack(11, 3, VoxelEntry.light(VoxelEntry.MAX_LIGHT, 0));
    private static final int MIN_SECTION_Y = MIN_BLOCK_Y / SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final long BIOME_ZOOM_SEED = 0x5EED_1234_ABCDL;
    private static final int STORED_LEVELS = DetailLevel.MAX - LOWEST_STORED_LEVEL + 1;
    private static final String INGEST_SERVICE = "ingest";
    private static final String SAVE_SERVICE = "save";
    private static final String DROP_GRACE_PROPERTY = "eminus.store.dropGraceHours";
    private static final String NO_GRACE_HOURS = "0";
    private static final long POLL_MILLIS = 1L;

    @TempDir
    Path folder;

    private final AtomicLong clock = new AtomicLong();
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final WorkerPool parked = WorkerPool.start(0);

    private DimensionRuntime runtime;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @AfterEach
    void stopThePools() {
        harness.close();
        parked.shutdown();
    }

    @Test
    void closingTheRuntimeWritesACellReleasedButNotYetSaved() {
        openRuntime(LOWEST_STORED_LEVEL);
        harness.run(() -> {
            CellHandle handle = runtime.getCells().open(KEY);
            handle.withCell(cell -> cell.trySet(1, 2, 3, ENTRY));
            handle.markDirty();
            runtime.getCells().release(handle);
        });

        runtime.close();

        assertEquals(ENTRY, storedEntry());
    }

    @Test
    void closingTheRuntimeWritesACellThatIsStillHeld() {
        openRuntime(LOWEST_STORED_LEVEL);
        harness.run(() -> {
            CellHandle handle = runtime.getCells().open(KEY);
            handle.withCell(cell -> cell.trySet(1, 2, 3, ENTRY));
            handle.markDirty();
        });

        runtime.close();

        assertEquals(ENTRY, storedEntry());
    }

    @Test
    void aRuntimeRaisedWithinTheGraceCoversColumnsFromTheLevelItsStoreStillHolds() {
        try (CellStore finest = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            CellWrites.write(finest, Cell.blank(KEY));
        }

        openRuntime(RAISED_STORED_LEVEL);
        runtime.getCoverage().tryCover(CHUNK_X, CHUNK_Z);
        runtime.getCoverage().persist(CHUNK_X, CHUNK_Z);
        runtime.close();

        Map<Long, Integer> columns = new HashMap<>();
        try (CellStore reopened = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            reopened.readColumns((chunk, lowestLevel, isCurrent) -> columns.put(chunk, lowestLevel));
        }

        assertEquals(Map.of(ColumnCoverage.pack(CHUNK_X, CHUNK_Z), LOWEST_STORED_LEVEL), columns);
    }

    @Test
    void aRuntimeOpenedPastTheGraceDropsTheCellsBelowOnASaveWorker() {
        try (CellStore finest = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            CellWrites.write(finest, Cell.blank(KEY));
        }

        WorkService<Void> save = harness.register(SAVE_SERVICE, () -> null);
        String grace = System.setProperty(DROP_GRACE_PROPERTY, NO_GRACE_HOURS);
        try {
            openRuntime(RAISED_STORED_LEVEL, save,
                    parked.register(INGEST_SERVICE, 1, WorkService.UNLIMITED, SectionPyramid::new));
        } finally {
            restoreProperty(DROP_GRACE_PROPERTY, grace);
        }

        CountDownLatch maintained = new CountDownLatch(1);
        save.enqueue(scratch -> maintained.countDown());
        WorkerHarness.await(maintained);
        runtime.close();

        assertNull(storedCell(KEY), "the cell below the raised level was still in the store");
    }

    @Test
    void closingTheRuntimeWaitsForASectionJobInsideItsMerge() throws InterruptedException {
        openRuntime(LOWEST_STORED_LEVEL, harness.register(INGEST_SERVICE, SectionPyramid::new));
        HeldMerge merge = holdTheFirstChange();
        IngestColumns.submit(runtime.getIngest(), column());
        WorkerHarness.await(merge.entered());

        assertEquals(STORED_LEVELS, changesSeenByTheClose(merge),
                "the close returned before the section in flight had merged every level");
        assertNotNull(storedCell(coarsestCell()), "the coarsest level of the section in flight was not saved");
    }

    @Test
    void closingTheRuntimeWaitsForAnImportedColumnInsideItsMerge() throws InterruptedException {
        openRuntime(LOWEST_STORED_LEVEL);
        HeldMerge merge = holdTheFirstChange();
        SavedColumn column = column();
        harness.getService().enqueue(scratch -> runtime.getIngest().tryIngestColumn(column, new SectionPyramid()));
        WorkerHarness.await(merge.entered());

        assertEquals(STORED_LEVELS, changesSeenByTheClose(merge),
                "the close returned before the section in flight had merged every level");
        assertNotNull(storedCell(coarsestCell()), "the coarsest level of the section in flight was not saved");
    }

    @Test
    void aStoreLeftOpenMergesEveryLevelOfItsColumnsAtTheNextIngest() {
        WorkService<SectionPyramid> ingest = harness.register(INGEST_SERVICE, SectionPyramid::new);
        openRuntime(LOWEST_STORED_LEVEL, ingest);
        ingestTheColumn(ingest);
        long coarser = sectionCell(COARSER_LEVEL);
        runtime.close();

        try (CellStore leftOpen = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            CellWrites.write(leftOpen, Cell.blank(coarser));

            openRuntime(LOWEST_STORED_LEVEL, ingest);
            ingestTheColumn(ingest);
            runtime.close();
        }

        Cell stored = storedCell(coarser);
        assertNotNull(stored);
        assertFalse(stored.isEmpty(), "the coarser level stayed as the store left open had it");
    }

    @Test
    void closingTheRuntimeWithACellTheStoreRefusedLeavesItsColumnsOutdated() throws SQLException {
        openRuntime(LOWEST_STORED_LEVEL);
        runtime.getCoverage().tryCover(CHUNK_X, CHUNK_Z);
        runtime.getCoverage().persist(CHUNK_X, CHUNK_Z);
        execute(REFUSE_CELL_WRITES);
        harness.run(() -> {
            CellHandle handle = runtime.getCells().open(KEY);
            handle.withCell(cell -> cell.trySet(1, 2, 3, ENTRY));
            handle.markDirty();
        });

        runtime.close();
        execute(ACCEPT_CELL_WRITES);

        Map<Long, Boolean> current = new HashMap<>();
        try (CellStore reopened = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            reopened.readColumns((chunk, lowestLevel, isCurrent) -> current.put(chunk, isCurrent));
        }

        assertEquals(Map.of(ColumnCoverage.pack(CHUNK_X, CHUNK_Z), false), current);
    }

    private void execute(String sql) throws SQLException {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + folder.resolve(SqliteCellStore.FILE_NAME));
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private void ingestTheColumn(WorkService<SectionPyramid> ingest) {
        IngestColumns.submit(runtime.getIngest(), column());
        CountDownLatch merged = new CountDownLatch(1);
        ingest.enqueue(pyramid -> merged.countDown());
        WorkerHarness.await(merged);
    }

    private void openRuntime(int lowestStoredLevel) {
        openRuntime(lowestStoredLevel,
                parked.register(INGEST_SERVICE, 1, WorkService.UNLIMITED, SectionPyramid::new));
    }

    private void openRuntime(int lowestStoredLevel, WorkService<SectionPyramid> ingest) {
        openRuntime(lowestStoredLevel, parked.register(SAVE_SERVICE, 1, WorkService.UNLIMITED, () -> null), ingest);
    }

    private void openRuntime(int lowestStoredLevel, WorkService<Void> save, WorkService<SectionPyramid> ingest) {
        runtime = new DimensionRuntime(
                new WorldIdentity(WORLD, SEED, DIMENSION), folder, new CellFrame(MIN_BLOCK_Y), lowestStoredLevel);
        runtime.createFolder();
        runtime.openStore(clock::get);
        runtime.openCells(save, ingest, clock::get);
    }

    private static void restoreProperty(String name, @Nullable String value) {
        if (value == null) {
            System.clearProperty(name);
        } else {
            System.setProperty(name, value);
        }
    }

    private HeldMerge holdTheFirstChange() {
        HeldMerge merge = new HeldMerge(new CountDownLatch(1), new CountDownLatch(1), new AtomicInteger());
        runtime.listenTo((handle, faceMask, edgeMask, occupancy, sequence) -> {
            merge.changes().incrementAndGet();
            merge.entered().countDown();
            WorkerHarness.await(merge.letGo());
            runtime.getCells().release(handle);
        });
        return merge;
    }

    private int changesSeenByTheClose(HeldMerge merge) throws InterruptedException {
        AtomicInteger seen = new AtomicInteger();
        Thread closer = new Thread(() -> {
            runtime.close();
            seen.set(merge.changes().get());
        });
        closer.setDaemon(true);
        closer.start();

        try {
            while (closer.getState() != Thread.State.WAITING && closer.getState() != Thread.State.TERMINATED) {
                Thread.sleep(POLL_MILLIS);
            }
        } finally {
            merge.letGo().countDown();
        }

        closer.join();
        return seen.get();
    }

    private long coarsestCell() {
        return sectionCell(DetailLevel.MAX);
    }

    private long sectionCell(int level) {
        return runtime.getFrame().keyAt(level, CHUNK_X * SectionPyramid.SECTION_SIDE_BLOCKS,
                (MIN_SECTION_Y + IngestColumns.BOTTOM) * SectionPyramid.SECTION_SIDE_BLOCKS,
                CHUNK_Z * SectionPyramid.SECTION_SIDE_BLOCKS);
    }

    private static SavedColumn column() {
        return IngestColumns.stone(CHUNK_X, CHUNK_Z, MIN_SECTION_Y, BIOME_ZOOM_SEED);
    }

    private long storedEntry() {
        Cell cell = storedCell(KEY);
        assertNotNull(cell);
        return cell.get(1, 2, 3);
    }

    private @Nullable Cell storedCell(long key) {
        try (CellStore reopened = SqliteCellStore.open(folder, LOWEST_STORED_LEVEL, NO_GRACE_MILLIS, clock::get)) {
            return reopened.read(key);
        }
    }

    private record HeldMerge(CountDownLatch entered, CountDownLatch letGo, AtomicInteger changes) {
    }
}
