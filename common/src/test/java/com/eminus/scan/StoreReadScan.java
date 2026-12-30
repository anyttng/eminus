package com.eminus.scan;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import com.eminus.cell.Cell;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.store.CellWrites;
import com.eminus.store.SqliteCellStore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoreReadScan {
    private static final Path REPORT = Path.of(System.getProperty("eminus.reports", "build/reports"))
            .resolve("scan").resolve("store-read.txt");
    private static final long SEED = 20261227L;
    private static final int LEVEL = DetailLevel.MIN;
    private static final long NO_GRACE_MILLIS = 0L;
    private static final int SPHERE_RADIUS_CELLS = 12;
    private static final int READER_COUNT = 8;
    private static final int WARM_UP_ROUNDS = 5;
    private static final int TIMED_ROUNDS = 15;
    private static final int MIN_HEIGHT = 8;
    private static final int HEIGHT_SPREAD = 16;
    private static final int COMMON_STATE = 1;
    private static final int RARE_STATE_ODDS = 12;
    private static final int RARE_STATE_COUNT = 8;
    private static final int BIOME = 4;
    private static final int SKY_LIGHT = 15;
    private static final double NANOS_PER_MICRO = 1_000.0;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    @TempDir
    Path folder;

    @Test
    void timeTheReadsOfAFarSphere() throws IOException, InterruptedException, ExecutionException {
        Random random = new Random(SEED);
        List<Long> keys = sphereKeys();
        Collections.shuffle(keys, random);

        List<String> rows = new ArrayList<>();
        try (SqliteCellStore store = SqliteCellStore.open(folder, LEVEL, NO_GRACE_MILLIS, () -> 0L)) {
            for (long key : keys) {
                CellWrites.write(store, terrainCell(key, random));
            }

            for (int readerCount : new int[] {1, READER_COUNT}) {
                rows.add(row(store, keys, readerCount));
            }
        }

        Files.createDirectories(REPORT.getParent());
        Files.write(REPORT, rows);
    }

    private static String row(SqliteCellStore store, List<Long> keys, int readerCount)
            throws InterruptedException, ExecutionException {
        long[] rounds = new long[TIMED_ROUNDS];
        long[] cells = new long[TIMED_ROUNDS];
        try (ExecutorService readers = Executors.newFixedThreadPool(readerCount)) {
            for (int round = -WARM_UP_ROUNDS; round < TIMED_ROUNDS; round++) {
                long started = System.nanoTime();
                long readNanos = readAll(store, keys, readers, readerCount);
                if (round >= 0) {
                    rounds[round] = System.nanoTime() - started;
                    cells[round] = readNanos / keys.size();
                }
            }
        }

        Arrays.sort(rounds);
        Arrays.sort(cells);
        return String.format(Locale.ROOT,
                "readers=%d cells=%d rounds=%d cell_us=%.1f cell_low_us=%.1f cell_high_us=%.1f round_ms=%.1f"
                        + " round_low_ms=%.1f round_high_ms=%.1f java=%s",
                readerCount, keys.size(), TIMED_ROUNDS, cells[TIMED_ROUNDS / 2] / NANOS_PER_MICRO,
                cells[0] / NANOS_PER_MICRO, cells[TIMED_ROUNDS - 1] / NANOS_PER_MICRO,
                rounds[TIMED_ROUNDS / 2] / NANOS_PER_MILLI, rounds[0] / NANOS_PER_MILLI,
                rounds[TIMED_ROUNDS - 1] / NANOS_PER_MILLI, Runtime.version());
    }

    private static long readAll(SqliteCellStore store, List<Long> keys, ExecutorService readers, int readerCount)
            throws InterruptedException, ExecutionException {
        AtomicInteger next = new AtomicInteger();
        List<Future<Long>> running = new ArrayList<>();
        for (int reader = 0; reader < readerCount; reader++) {
            running.add(readers.submit(() -> readShare(store, keys, next)));
        }

        long nanos = 0L;
        for (Future<Long> share : running) {
            nanos += share.get();
        }
        return nanos;
    }

    private static long readShare(SqliteCellStore store, List<Long> keys, AtomicInteger next) {
        long nanos = 0L;
        for (int at = next.getAndIncrement(); at < keys.size(); at = next.getAndIncrement()) {
            long started = System.nanoTime();
            Cell read = store.read(keys.get(at));
            nanos += System.nanoTime() - started;
            assertNotNull(read);
        }
        return nanos;
    }

    private static List<Long> sphereKeys() {
        int reach = SPHERE_RADIUS_CELLS;
        List<Long> keys = new ArrayList<>();
        for (int y = -reach; y <= reach; y++) {
            for (int z = -reach; z <= reach; z++) {
                for (int x = -reach; x <= reach; x++) {
                    if (x * x + y * y + z * z <= reach * reach) {
                        keys.add(CellKey.pack(LEVEL, x, y, z));
                    }
                }
            }
        }
        return keys;
    }

    private static Cell terrainCell(long key, Random random) {
        Cell cell = Cell.blank(key);
        for (int z = 0; z < DetailLevel.VOXELS_PER_SIDE; z++) {
            for (int x = 0; x < DetailLevel.VOXELS_PER_SIDE; x++) {
                int height = MIN_HEIGHT + random.nextInt(HEIGHT_SPREAD);
                for (int y = 0; y < height; y++) {
                    int state = random.nextInt(RARE_STATE_ODDS) == 0
                            ? COMMON_STATE + 1 + random.nextInt(RARE_STATE_COUNT) : COMMON_STATE;
                    int light = VoxelEntry.light(y == height - 1 ? SKY_LIGHT : 0, 0);
                    cell.trySet(x, y, z, VoxelEntry.pack(state, BIOME, light));
                }
            }
        }
        return cell;
    }
}
