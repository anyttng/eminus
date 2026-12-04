package com.eminus.render.arena;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class ArenaChurnTest {
    private static final int ARENA_SEGMENTS = 100_000;
    private static final int HIGH_WATER_PERCENT = 85;
    private static final int WHOLE_PERCENT = 100;
    private static final int MIN_QUAD_COUNT = 2_000;
    private static final int MAX_QUAD_COUNT = 23_000;
    private static final int EVICTIONS_PER_CYCLE = 64;
    private static final int BUILDS_PER_CYCLE = 32;
    private static final int CYCLE_COUNT = 2_000;
    private static final long SEED = 20260912L;

    private record Placed(int segment, int quadCount) {
    }

    private final ArenaAllocator allocator = new ArenaAllocator(ARENA_SEGMENTS);
    private final List<Placed> live = new ArrayList<>();
    private final Random churn = new Random(SEED);

    private int refusalCount;
    private int tightest = Integer.MAX_VALUE;

    @Test
    void underSteadyChurnNoMeshIsRefusedWhileTheFreeSpaceCouldHoldIt() {
        fillToTheHighWaterMark();

        for (int cycle = 0; cycle < CYCLE_COUNT; cycle++) {
            if (isOverTheHighWaterMark()) {
                evictScattered(EVICTIONS_PER_CYCLE);
            }

            for (int build = 0; build < BUILDS_PER_CYCLE; build++) {
                place(nextQuadCount(), cycle);
            }
        }

        assertTrue(tightest >= ArenaAllocator.segmentsFor(MAX_QUAD_COUNT),
                "The largest free run fell to " + tightest + " segments against a largest request of "
                        + ArenaAllocator.segmentsFor(MAX_QUAD_COUNT) + "; the mark left "
                        + allocator.getFreeSegmentCount() + " segments free across " + allocator.getFreeRunCount()
                        + " runs holding " + live.size() + " meshes, and " + refusalCount + " were refused");
    }

    private boolean isOverTheHighWaterMark() {
        return (long) allocator.getUsedSegmentCount() * WHOLE_PERCENT >= (long) ARENA_SEGMENTS * HIGH_WATER_PERCENT;
    }

    private void fillToTheHighWaterMark() {
        while (!isOverTheHighWaterMark()) {
            place(nextQuadCount(), 0);
        }
    }

    private void place(int quadCount, int cycle) {
        int wanted = ArenaAllocator.segmentsFor(quadCount);
        int free = allocator.getFreeSegmentCount();
        int segment = allocator.allocate(quadCount);
        tightest = Math.min(tightest, allocator.largestFreeRunSegments());

        if (segment == ArenaAllocator.NO_SEGMENT) {
            refusalCount++;
            assertTrue(free < wanted, "Cycle " + cycle + ": a mesh of " + quadCount + " quads wanting " + wanted
                    + " segments was refused while " + free + " segments were free, the largest run "
                    + allocator.largestFreeRunSegments() + " segments across " + allocator.getFreeRunCount() + " runs");
            return;
        }

        live.add(new Placed(segment, quadCount));
    }

    private void evictScattered(int count) {
        for (int evicted = 0; evicted < count && !live.isEmpty(); evicted++) {
            int at = churn.nextInt(live.size());
            Placed gone = live.set(at, live.get(live.size() - 1));
            live.remove(live.size() - 1);
            allocator.free(gone.segment(), gone.quadCount());
        }
    }

    private int nextQuadCount() {
        return MIN_QUAD_COUNT + churn.nextInt(MAX_QUAD_COUNT - MIN_QUAD_COUNT);
    }
}
