package com.eminus.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import com.eminus.cell.Cell;
import com.eminus.cell.CellKey;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.Dictionary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.sqlite.SQLiteDataSource;

@Timeout(60)
class SqliteCellStoreTest {
    private static final String BLOCKS = "blocks";
    private static final String BIOMES = "biomes";
    private static final long STONE = VoxelEntry.pack(17, 4, VoxelEntry.light(0, 0));
    private static final int LOWEST_LEVEL = 0;
    private static final int SPARSE_PAGE_SIZE_BYTES = 512;
    private static final int FRESH_PAGE_SIZE_BYTES = 1024;
    private static final int OLDER_PAGE_SIZE_BYTES = 4096;
    private static final String READ_PAGE_SIZE = "PRAGMA page_size";
    private static final int SPARSE_CELLS = 12;
    private static final long SPARSE_GROWN_BYTES = 1024L * 1024L;
    private static final long SPARSE_VACUUMED_BYTES = 256L * 1024L;
    private static final long COLUMN_A = ColumnCoverage.pack(3, -7);
    private static final long COLUMN_B = ColumnCoverage.pack(-12, 40);
    private static final int RAISED_LEVEL = 1;
    private static final int COARSER_LEVEL = 2;
    private static final String COUNT_COLUMNS_TABLE =
            "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'columns'";
    private static final String COUNT_META_TABLE =
            "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'meta'";
    private static final String COUNT_META_ROWS = "SELECT count(*) FROM meta";
    private static final String COUNT_CELLS = "SELECT count(*) FROM cells";
    private static final int CELLS_AT_LEVEL_ZERO_AND_UP = 2;
    private static final long NO_GRACE_MILLIS = 0L;
    private static final long GRACE_MILLIS = 2L * 60L * 60L * 1000L;
    private static final long MINUTE_MILLIS = 60L * 1000L;
    private static final int READER_COUNT = 4;
    private static final int REWRITE_COUNT = 40;
    private static final int LAST_VOXEL = DetailLevel.VOXELS_PER_SIDE - 1;
    private static final long DIRT = VoxelEntry.pack(18, 4, VoxelEntry.light(0, 0));
    private static final String WAL_SUFFIX = "-wal";

    @TempDir
    Path folder;

    private long now;

    @Test
    void aFreshStoreGetsTheSchemaAndTheFormatVersion() throws SQLException {
        open(LOWEST_LEVEL).close();

        assertEquals(StoreFormat.VERSION, readInt("PRAGMA user_version"));
        assertEquals(1, readInt("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'cells'"));
        assertEquals(1, readInt("SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'dictionary'"));
        assertEquals(1, readInt(COUNT_COLUMNS_TABLE));
    }

    @Test
    void coveredColumnsComeBackOnceEachAfterAReopen() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
            store.putColumn(COLUMN_B, LOWEST_LEVEL);
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
        }

        List<Long> read = new ArrayList<>();
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.readColumns((chunk, lowestLevel, isCurrent) -> read.add(chunk));
        }

        assertEquals(2, read.size());
        assertEquals(Set.of(COLUMN_A, COLUMN_B), new HashSet<>(read));
    }

    @ParameterizedTest
    @MethodSource("olderVersions")
    void anOlderStoreKeepsItsCellsAndDictionaryUnderTheCurrentVersion(int version) throws SQLException {
        long key = CellKey.pack(1, 2, 3, 4);
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            CellWrites.write(store, Cell.blank(key));
            store.putDictionaryEntry(BLOCKS, 0, "minecraft:air");
        }

        execute("PRAGMA user_version = " + version);

        List<String> blocks = new ArrayList<>();
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertTrue(store.isUpgraded());
            assertNotNull(store.read(key));
            store.readDictionary(BLOCKS, (id, value) -> blocks.add(value));
        }

        assertEquals(List.of("minecraft:air"), blocks);
        assertEquals(StoreFormat.VERSION, readInt("PRAGMA user_version"));
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertFalse(store.isUpgraded());
        }
    }

    @Test
    void aFreshOrCurrentStoreIsNotUpgraded() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertFalse(store.isUpgraded());
        }

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertFalse(store.isUpgraded());
        }
    }

    @Test
    void theColumnsOfAnOlderStoreComeBackOutdatedAtTheirLevel() throws SQLException {
        givenAnOlderColumnsTable("chunk INTEGER PRIMARY KEY, lowest INTEGER NOT NULL", COLUMN_A + ", " + RAISED_LEVEL);

        assertEquals(Map.of(COLUMN_A, new Column(RAISED_LEVEL, false)), columnStates(LOWEST_LEVEL));
    }

    @Test
    void anOlderColumnsTableWithoutTheLowestLevelHoldsItsColumnsFromTheFinestLevel() throws SQLException {
        givenAnOlderColumnsTable("chunk INTEGER PRIMARY KEY", String.valueOf(COLUMN_A));

        assertEquals(Map.of(COLUMN_A, new Column(DetailLevel.MIN, false)), columnStates(LOWEST_LEVEL));
    }

    @Test
    void anOlderStoreWithoutAColumnsTableGainsAnEmptyOne() throws SQLException {
        open(LOWEST_LEVEL).close();
        execute("DROP TABLE columns");
        execute("PRAGMA user_version = " + (StoreFormat.VERSION - 1));

        assertTrue(columnStates(LOWEST_LEVEL).isEmpty());
        assertEquals(1, readInt(COUNT_COLUMNS_TABLE));
    }

    @Test
    void aColumnCoveredAgainAfterTheUpgradeComesBackCurrent() throws SQLException {
        givenAnOlderColumnsTable("chunk INTEGER PRIMARY KEY, lowest INTEGER NOT NULL", COLUMN_A + ", " + LOWEST_LEVEL,
                COLUMN_B + ", " + LOWEST_LEVEL);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
        }

        assertEquals(Map.of(COLUMN_A, new Column(LOWEST_LEVEL, true), COLUMN_B, new Column(LOWEST_LEVEL, false)),
                columnStates(LOWEST_LEVEL));
    }

    @Test
    void theColumnsOfAStoreLeftOpenComeBackOutdated() {
        try (SqliteCellStore leftOpen = open(LOWEST_LEVEL)) {
            leftOpen.putColumn(COLUMN_A, LOWEST_LEVEL);

            assertEquals(Map.of(COLUMN_A, new Column(LOWEST_LEVEL, false)), columnStates(LOWEST_LEVEL));
        }
    }

    @Test
    void theColumnsOfAStoreClosedCleanlyComeBackCurrent() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
        }

        assertEquals(Map.of(COLUMN_A, new Column(LOWEST_LEVEL, true)), columnStates(LOWEST_LEVEL));
    }

    @Test
    void theColumnsOfAStoreClosedUncleanComeBackOutdated() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
            store.leaveUnclean();
        }

        assertEquals(Map.of(COLUMN_A, new Column(LOWEST_LEVEL, false)), columnStates(LOWEST_LEVEL));
    }

    @Test
    void theStoreRunsInWalMode() throws SQLException {
        open(LOWEST_LEVEL).close();

        assertEquals("wal", readString("PRAGMA journal_mode"));
    }

    @Test
    void aFreshStoreTakesOneKibPages() throws SQLException {
        open(LOWEST_LEVEL).close();

        assertEquals(FRESH_PAGE_SIZE_BYTES, readInt(READ_PAGE_SIZE));
    }

    @Test
    void aStoreOfLargerPagesKeepsThemAcrossReopens() throws SQLException {
        givenThePageSize(OLDER_PAGE_SIZE_BYTES);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            CellWrites.write(store, Cell.blank(CellKey.pack(1, 2, 3, 4)));
        }
        open(LOWEST_LEVEL).close();

        assertEquals(OLDER_PAGE_SIZE_BYTES, readInt(READ_PAGE_SIZE));
        assertEquals("wal", readString("PRAGMA journal_mode"));
    }

    @Test
    void aStoreOfAnotherFormatVersionRefusesToOpen() throws SQLException {
        open(LOWEST_LEVEL).close();
        execute("PRAGMA user_version = " + (StoreFormat.VERSION + 1));

        StoreException refused = assertThrows(StoreException.class, () -> open(LOWEST_LEVEL));
        assertTrue(refused.getMessage().contains(String.valueOf(StoreFormat.VERSION + 1)));
    }

    @Test
    void aWrittenCellComesBackAtEveryLevel() {
        for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
            long key = CellKey.pack(level, level - 2, level, -level);
            Cell cell = Cell.blank(key);
            cell.trySet(level, 1, 2, STONE);

            try (SqliteCellStore store = open(LOWEST_LEVEL)) {
                CellWrites.write(store, cell);
            }

            try (SqliteCellStore store = open(LOWEST_LEVEL)) {
                Cell read = store.read(key);

                assertNotNull(read);
                assertEquals(key, read.getKey());
                assertEquals(cell.getOccupancy(), read.getOccupancy());
                assertEquals(STONE, read.get(level, 1, 2));
                assertEquals(VoxelEntry.AIR, read.get(0, 0, 0));
            }
        }
    }

    @Test
    void anAbsentCellAndADeletedCellBothReadAsNull() {
        long key = CellKey.pack(1, 4, 5, 6);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertNull(store.read(key));

            CellWrites.write(store, Cell.blank(key));
            assertNotNull(store.read(key));

            store.delete(key);
            assertNull(store.read(key));
        }
    }

    @Test
    void aDamagedRecordIsDeletedAndReadsAsAbsent() throws SQLException {
        long key = CellKey.pack(2, 7, 0, -7);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            CellWrites.write(store, Cell.blank(key));
        }

        execute("UPDATE cells SET data = x'0102030405060708' WHERE key = " + key);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            assertNull(store.read(key));
        }

        assertEquals(0, readInt("SELECT count(*) FROM cells"));
    }

    @Test
    void aLevelOutsideTheStoredRangeIsRefused() {
        int lowest = 2;

        try (SqliteCellStore store = open(lowest)) {
            Cell tooFine = Cell.blank(CellKey.pack(lowest - 1, 0, 0, 0));
            Cell tooCoarse = Cell.blank(CellKey.pack(DetailLevel.MAX + 1, 0, 0, 0));

            assertThrows(IllegalArgumentException.class, () -> CellWrites.write(store, tooFine));
            assertThrows(IllegalArgumentException.class, () -> CellWrites.write(store, tooCoarse));
            CellWrites.write(store, Cell.blank(CellKey.pack(lowest, 0, 0, 0)));
        }
    }

    @Test
    void dictionaryEntriesComeBackInIdOrderUnderTheirOwnName() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putDictionaryEntry(BLOCKS, 2, "minecraft:grass_block");
            store.putDictionaryEntry(BLOCKS, 0, "minecraft:air");
            store.putDictionaryEntry(BLOCKS, 1, "minecraft:stone");
            store.putDictionaryEntry(BIOMES, 0, "minecraft:plains");
        }

        List<String> blocks = new ArrayList<>();
        List<String> biomes = new ArrayList<>();
        Dictionary<String> dictionary = new Dictionary<>((id, value) -> {
        });

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.readDictionary(BLOCKS, (id, value) -> blocks.add(id + "=" + value));
            store.readDictionary(BIOMES, (id, value) -> biomes.add(id + "=" + value));
            store.readDictionary(BLOCKS, dictionary::load);
        }

        assertEquals(List.of("0=minecraft:air", "1=minecraft:stone", "2=minecraft:grass_block"), blocks);
        assertEquals(List.of("0=minecraft:plains"), biomes);
        assertEquals("minecraft:stone", dictionary.value(1));
        assertEquals(3, dictionary.getSize());
    }

    @Test
    void closingAStoreOfMostlyFreePagesShrinksTheFile() throws SQLException, IOException {
        givenThePageSize(SPARSE_PAGE_SIZE_BYTES);
        Random random = new Random(20260909L);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            for (int cell = 0; cell < SPARSE_CELLS; cell++) {
                CellWrites.write(store, noisyCell(CellKey.pack(0, cell, 0, 0), random));
            }
        }

        long grown = Files.size(file());

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            for (int cell = 0; cell < SPARSE_CELLS; cell++) {
                store.delete(CellKey.pack(0, cell, 0, 0));
            }
        }

        assertTrue(grown > SPARSE_GROWN_BYTES, "the store never grew: " + grown + " bytes");
        assertTrue(Files.size(file()) < SPARSE_VACUUMED_BYTES,
                "the store was not vacuumed: " + Files.size(file()) + " bytes");
    }

    @Test
    void aRaiseWithNoGraceDropsTheCellsBelowItAtOnceAndShrinksTheFile() throws SQLException, IOException {
        givenThePageSize(SPARSE_PAGE_SIZE_BYTES);
        Random random = new Random(20260916L);
        int raised = 1;

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            for (int cell = 0; cell < SPARSE_CELLS; cell++) {
                CellWrites.write(store, noisyCell(CellKey.pack(0, cell, 0, 0), random));
            }
            for (int level = raised; level <= DetailLevel.MAX; level++) {
                CellWrites.write(store, Cell.blank(CellKey.pack(level, 0, 0, 0)));
            }
        }

        long grown = Files.size(file());

        try (SqliteCellStore store = open(raised)) {
            store.maintain();
            for (int cell = 0; cell < SPARSE_CELLS; cell++) {
                assertNull(store.read(CellKey.pack(0, cell, 0, 0)));
            }
            for (int level = raised; level <= DetailLevel.MAX; level++) {
                assertNotNull(store.read(CellKey.pack(level, 0, 0, 0)));
            }
        }

        assertTrue(grown > SPARSE_GROWN_BYTES, "the store never grew: " + grown + " bytes");
        assertTrue(Files.size(file()) < SPARSE_VACUUMED_BYTES,
                "the store was not vacuumed: " + Files.size(file()) + " bytes");
        assertEquals(DetailLevel.MAX - raised + 1, readInt(COUNT_CELLS));
    }

    @Test
    void reopeningAtAHigherLevelLiftsTheColumnsCoveredBelowItToThatLevel() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
            store.putColumn(COLUMN_B, COARSER_LEVEL);
        }

        try (SqliteCellStore store = open(RAISED_LEVEL)) {
            store.maintain();
        }

        assertEquals(Map.of(COLUMN_A, RAISED_LEVEL, COLUMN_B, COARSER_LEVEL), columnsAt(RAISED_LEVEL));
    }

    @Test
    void aColumnCoveredAgainKeepsTheLowestLevelItWasCoveredAt() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.putColumn(COLUMN_A, RAISED_LEVEL);
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
            store.putColumn(COLUMN_A, RAISED_LEVEL);
        }

        assertEquals(Map.of(COLUMN_A, LOWEST_LEVEL), columnsAt(LOWEST_LEVEL));
    }

    @Test
    void aRaiseAndAReturnWithinTheGraceKeepTheCellsBelowAndTheirColumns() throws SQLException {
        givenCellsAtLevelZeroAndUp();

        playAt(RAISED_LEVEL, GRACE_MILLIS - MINUTE_MILLIS);

        try (SqliteCellStore store = open(LOWEST_LEVEL, GRACE_MILLIS)) {
            assertNotNull(store.read(cellAt(DetailLevel.MIN)));
            assertNotNull(store.read(cellAt(RAISED_LEVEL)));
        }

        assertEquals(Map.of(COLUMN_A, LOWEST_LEVEL), columnsAt(LOWEST_LEVEL));
        assertEquals(0, readInt(COUNT_META_ROWS));
    }

    @Test
    void aRaiseHeldForTheGraceDropsTheCellsBelowAtTheNextOpen() throws SQLException {
        givenCellsAtLevelZeroAndUp();

        playAt(RAISED_LEVEL, GRACE_MILLIS / 2);

        try (SqliteCellStore store = open(RAISED_LEVEL, GRACE_MILLIS)) {
            assertNotNull(store.read(cellAt(DetailLevel.MIN)));
            now += GRACE_MILLIS / 2;
        }

        Map<Long, Integer> columns = new HashMap<>();
        try (SqliteCellStore store = open(RAISED_LEVEL, GRACE_MILLIS)) {
            store.maintain();
            assertNull(store.read(cellAt(DetailLevel.MIN)));
            assertNotNull(store.read(cellAt(RAISED_LEVEL)));
            store.readColumns((chunk, lowestLevel, isCurrent) -> columns.put(chunk, lowestLevel));
        }

        assertEquals(Map.of(COLUMN_A, RAISED_LEVEL), columns);
        assertEquals(0, readInt(COUNT_META_ROWS));
    }

    @Test
    void aRaiseToAnotherLevelStartsItsGraceAgain() {
        givenCellsAtLevelZeroAndUp();

        playAt(RAISED_LEVEL, GRACE_MILLIS - MINUTE_MILLIS);

        playAt(COARSER_LEVEL, MINUTE_MILLIS);

        try (SqliteCellStore store = open(COARSER_LEVEL, GRACE_MILLIS)) {
            assertNotNull(store.read(cellAt(DetailLevel.MIN)));
            assertNotNull(store.read(cellAt(RAISED_LEVEL)));
        }
    }

    @ParameterizedTest
    @MethodSource("raisableLevels")
    void aRaiseByOneLevelKeepsTheLevelBelowUntilTheGraceIsSpentThere(int from) {
        givenCellsAtEveryLevel();
        open(from).close();

        playAt(from + 1, GRACE_MILLIS - MINUTE_MILLIS);
        try (SqliteCellStore store = open(from, GRACE_MILLIS)) {
            assertNotNull(store.read(cellAt(from)));
        }

        playAt(from + 1, GRACE_MILLIS);
        try (SqliteCellStore store = open(from + 1, GRACE_MILLIS)) {
            store.maintain();
            assertNull(store.read(cellAt(from)));
            assertNotNull(store.read(cellAt(from + 1)));
        }
    }

    @ParameterizedTest
    @MethodSource("lowerableRaisedLevels")
    void aLowerRaisedLevelKeepsTheCellsBelowItAndStartsItsGraceAgain(int to) throws SQLException {
        givenCellsAtEveryLevel();

        playAt(to + 1, GRACE_MILLIS - MINUTE_MILLIS);
        playAt(to, MINUTE_MILLIS);

        try (SqliteCellStore store = open(to, GRACE_MILLIS)) {
            for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
                assertNotNull(store.read(cellAt(level)));
            }
        }

        assertEquals(to, readInt("SELECT value FROM meta WHERE name = 'raised_level'"));
    }

    @Test
    void aRaiseWithinTheGraceHoldsAndAcceptsTheLowestLevelStillStored() {
        givenCellsAtEveryLevel();

        try (SqliteCellStore store = open(RAISED_LEVEL, GRACE_MILLIS)) {
            assertEquals(DetailLevel.MIN, store.getHeldLevel());
            CellWrites.write(store, Cell.blank(cellAt(DetailLevel.MIN)));
        }

        try (SqliteCellStore store = open(RAISED_LEVEL)) {
            store.maintain();
        }

        try (SqliteCellStore store = open(DetailLevel.MAX, GRACE_MILLIS)) {
            assertEquals(RAISED_LEVEL, store.getHeldLevel());
            assertThrows(IllegalArgumentException.class, () -> CellWrites.write(store, Cell.blank(cellAt(DetailLevel.MIN))));
        }
    }

    @Test
    void aRaiseHeldForTheGraceHoldsOnlyItsOwnLevelAfterwards() {
        givenCellsAtEveryLevel();
        playAt(RAISED_LEVEL, GRACE_MILLIS);

        try (SqliteCellStore store = open(RAISED_LEVEL, GRACE_MILLIS)) {
            assertEquals(RAISED_LEVEL, store.getHeldLevel());
            assertThrows(IllegalArgumentException.class, () -> CellWrites.write(store, Cell.blank(cellAt(DetailLevel.MIN))));
        }
    }

    @Test
    void anOpenWithADropDueLeavesTheCellsBelowInTheFileAndHoldsTheRaisedLevel() throws SQLException {
        givenCellsAtLevelZeroAndUp();

        try (SqliteCellStore store = open(RAISED_LEVEL)) {
            assertEquals(RAISED_LEVEL, store.getHeldLevel());
            assertEquals(CELLS_AT_LEVEL_ZERO_AND_UP, readInt(COUNT_CELLS));
        }
    }

    @Test
    void aDropLeftUndoneIsStillDueAtTheNextOpen() throws SQLException {
        givenCellsAtLevelZeroAndUp();
        playAt(RAISED_LEVEL, GRACE_MILLIS);
        open(RAISED_LEVEL, GRACE_MILLIS).close();

        try (SqliteCellStore store = open(RAISED_LEVEL, GRACE_MILLIS)) {
            assertEquals(RAISED_LEVEL, store.getHeldLevel());
            store.maintain();
            assertNull(store.read(cellAt(DetailLevel.MIN)));
        }

        assertEquals(0, readInt(COUNT_META_ROWS));
    }

    @Test
    void readsAndWritesIssuedDuringTheMaintenanceCompleteWithNoStoreError() throws Exception {
        givenThePageSize(SPARSE_PAGE_SIZE_BYTES);
        Random random = new Random(20261119L);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            for (int cell = 0; cell < SPARSE_CELLS; cell++) {
                CellWrites.write(store, noisyCell(CellKey.pack(0, cell, 0, 0), random));
            }

            CellWrites.write(store, Cell.blank(cellAt(RAISED_LEVEL)));
        }

        try (SqliteCellStore store = open(RAISED_LEVEL)) {
            int writeCount = 1;
            CellWrites.write(store, Cell.blank(CellKey.pack(RAISED_LEVEL, writeCount, 0, 0)));
            CompletableFuture<Void> maintenance = CompletableFuture.runAsync(store::maintain);
            while (!maintenance.isDone()) {
                CellWrites.write(store, Cell.blank(CellKey.pack(RAISED_LEVEL, ++writeCount, 0, 0)));
                assertNotNull(store.read(cellAt(RAISED_LEVEL)));
            }

            maintenance.get();
            assertNotNull(store.read(CellKey.pack(RAISED_LEVEL, writeCount, 0, 0)));
            assertNull(store.read(CellKey.pack(0, 0, 0, 0)));
        }
    }

    @Test
    void readersBesideAWriterSeeOnlyWholeCells() throws Exception {
        long key = cellAt(LOWEST_LEVEL);
        Random random = new Random(20261227L);
        byte[] stone = CellRecord.encode(markedCell(key, STONE, random));
        byte[] dirt = CellRecord.encode(markedCell(key, DIRT, random));

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            store.write(key, 0, stone);
            CountDownLatch reading = new CountDownLatch(READER_COUNT);
            CompletableFuture<Void> writer = CompletableFuture.runAsync(() -> {
                awaitQuietly(reading);
                for (int write = 0; write < REWRITE_COUNT; write++) {
                    store.write(key, 0, write % 2 == 0 ? dirt : stone);
                }
            });

            onEveryReader(() -> {
                assertWhole(store.read(key));
                reading.countDown();
                while (!writer.isDone()) {
                    assertWhole(store.read(key));
                }
            });
            writer.get();
        }
    }

    @Test
    void aReaderThatReadACellBeforeAWriteReadsTheNewOneAfterIt() {
        long key = cellAt(LOWEST_LEVEL);
        Random random = new Random(20261228L);

        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            CellWrites.write(store, markedCell(key, STONE, random));
            assertEquals(STONE, store.read(key).get(0, 0, 0));

            CellWrites.write(store, markedCell(key, DIRT, random));
            assertEquals(DIRT, store.read(key).get(0, 0, 0));
        }
    }

    @Test
    void aCloseDuringReadsRefusesLaterOnesAndLeavesNoConnectionOpen() throws Exception {
        long key = cellAt(LOWEST_LEVEL);
        SqliteCellStore store = open(LOWEST_LEVEL);
        CellWrites.write(store, Cell.blank(key));
        CountDownLatch reading = new CountDownLatch(READER_COUNT);
        CompletableFuture<Void> closer = CompletableFuture.runAsync(() -> {
            awaitQuietly(reading);
            store.close();
        });

        onEveryReader(() -> {
            assertNotNull(store.read(key));
            reading.countDown();
            assertThrows(StoreException.class, () -> {
                while (true) {
                    assertNotNull(store.read(key));
                }
            });
        });
        closer.get();

        assertFalse(Files.exists(folder.resolve(SqliteCellStore.FILE_NAME + WAL_SUFFIX)));
    }

    @Test
    void aStoreWithoutTheMetaTableGainsItAtTheNextOpen() throws SQLException {
        open(LOWEST_LEVEL).close();
        execute("DROP TABLE meta");

        open(LOWEST_LEVEL).close();

        assertEquals(1, readInt(COUNT_META_TABLE));
        assertEquals(StoreFormat.VERSION, readInt("PRAGMA user_version"));
    }

    private static void onEveryReader(Runnable body) throws Exception {
        List<CompletableFuture<Void>> readers = new ArrayList<>();
        for (int reader = 0; reader < READER_COUNT; reader++) {
            readers.add(CompletableFuture.runAsync(body, task -> new Thread(task).start()));
        }

        for (CompletableFuture<Void> reader : readers) {
            reader.get();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static Cell markedCell(long key, long mark, Random random) {
        Cell cell = noisyCell(key, random);
        cell.trySet(0, 0, 0, mark);
        cell.trySet(LAST_VOXEL, LAST_VOXEL, LAST_VOXEL, mark);
        return cell;
    }

    private static void assertWhole(Cell read) {
        assertNotNull(read);
        long mark = read.get(0, 0, 0);
        assertTrue(mark == STONE || mark == DIRT);
        assertEquals(mark, read.get(LAST_VOXEL, LAST_VOXEL, LAST_VOXEL));
    }

    private void givenCellsAtLevelZeroAndUp() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            CellWrites.write(store, Cell.blank(cellAt(DetailLevel.MIN)));
            CellWrites.write(store, Cell.blank(cellAt(RAISED_LEVEL)));
            store.putColumn(COLUMN_A, LOWEST_LEVEL);
        }
    }

    private static IntStream raisableLevels() {
        return IntStream.range(DetailLevel.MIN, DetailLevel.MAX);
    }

    private static IntStream lowerableRaisedLevels() {
        return IntStream.range(DetailLevel.MIN + 1, DetailLevel.MAX);
    }

    private static long cellAt(int level) {
        return CellKey.pack(level, 0, 0, 0);
    }

    private void givenCellsAtEveryLevel() {
        try (SqliteCellStore store = open(LOWEST_LEVEL)) {
            for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
                CellWrites.write(store, Cell.blank(cellAt(level)));
            }
        }
    }

    private void playAt(int level, long millis) {
        SqliteCellStore store = open(level, GRACE_MILLIS);
        now += millis;
        store.close();
    }

    private SqliteCellStore open(int level) {
        return open(level, NO_GRACE_MILLIS);
    }

    private SqliteCellStore open(int level, long graceMillis) {
        return SqliteCellStore.open(folder, level, graceMillis, () -> now);
    }

    private Map<Long, Integer> columnsAt(int level) {
        Map<Long, Integer> columns = new HashMap<>();
        columnStates(level).forEach((chunk, column) -> columns.put(chunk, column.lowestLevel()));
        return columns;
    }

    private Map<Long, Column> columnStates(int level) {
        Map<Long, Column> columns = new HashMap<>();
        try (SqliteCellStore store = open(level)) {
            store.readColumns((chunk, lowestLevel, isCurrent) -> columns.put(chunk, new Column(lowestLevel, isCurrent)));
        }

        return columns;
    }

    private void givenAnOlderColumnsTable(String fields, String... rows) throws SQLException {
        open(LOWEST_LEVEL).close();
        execute("DROP TABLE columns");
        execute("CREATE TABLE columns (" + fields + ")");
        for (String row : rows) {
            execute("INSERT INTO columns VALUES (" + row + ")");
        }

        execute("PRAGMA user_version = " + (StoreFormat.VERSION - 1));
    }

    private static IntStream olderVersions() {
        return IntStream.range(1, StoreFormat.VERSION);
    }

    private record Column(int lowestLevel, boolean isCurrent) {
    }

    private static Cell noisyCell(long key, Random random) {
        Cell cell = Cell.blank(key);
        for (int y = 0; y < DetailLevel.VOXELS_PER_SIDE; y++) {
            for (int z = 0; z < DetailLevel.VOXELS_PER_SIDE; z++) {
                for (int x = 0; x < DetailLevel.VOXELS_PER_SIDE; x++) {
                    cell.trySet(x, y, z, VoxelEntry.pack(random.nextInt(1 << 24) + 1, random.nextInt(1 << 12),
                            VoxelEntry.light(random.nextInt(16), random.nextInt(16))));
                }
            }
        }

        return cell;
    }

    private void givenThePageSize(int pageSizeBytes) throws SQLException {
        try (Connection connection = rawConnection(); Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA page_size = " + pageSizeBytes);
            statement.execute("CREATE TABLE sizing (x INTEGER)");
            statement.execute("DROP TABLE sizing");
        }
    }

    private Path file() {
        return folder.resolve(SqliteCellStore.FILE_NAME);
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = rawConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private int readInt(String sql) throws SQLException {
        try (Connection connection = rawConnection(); Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private String readString(String sql) throws SQLException {
        try (Connection connection = rawConnection(); Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getString(1);
        }
    }

    private Connection rawConnection() throws SQLException {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + file());
        return source.getConnection();
    }
}
