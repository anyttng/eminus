package com.eminus.render.arena;

import it.unimi.dsi.fastutil.longs.LongArrayList;

public final class ArenaAllocator {
    public static final int QUADS_PER_SEGMENT = 256;
    public static final int NO_SEGMENT = -1;

    private static final int START_SHIFT = 32;
    private static final long LENGTH_MASK = 0xFFFFFFFFL;

    private final LongArrayList free = new LongArrayList();

    private int segmentCount;

    private int usedSegmentCount;

    public ArenaAllocator(int segmentCount) {
        if (segmentCount <= 0) {
            throw new IllegalArgumentException("An arena of " + segmentCount + " segments holds nothing.");
        }

        this.segmentCount = segmentCount;
        free.add(range(0, segmentCount));
    }

    public static int segmentsFor(int quadCount) {
        return (quadCount + QUADS_PER_SEGMENT - 1) / QUADS_PER_SEGMENT;
    }

    public int getSegmentCount() {
        return segmentCount;
    }

    public int getUsedSegmentCount() {
        return usedSegmentCount;
    }

    public int getFreeSegmentCount() {
        return segmentCount - usedSegmentCount;
    }

    public int largestFreeRunSegments() {
        int largest = 0;

        for (int index = 0; index < free.size(); index++) {
            largest = Math.max(largest, lengthSegments(free.getLong(index)));
        }

        return largest;
    }

    public int getFreeRunCount() {
        return free.size();
    }

    public void grow(int segmentCount) {
        if (segmentCount <= this.segmentCount) {
            throw new IllegalArgumentException(
                    "An arena of " + this.segmentCount + " segments does not grow to " + segmentCount + " segments.");
        }

        free.add(range(this.segmentCount, segmentCount - this.segmentCount));
        this.segmentCount = segmentCount;
        if (free.size() > 1) {
            mergeWithNext(free.size() - 2);
        }
    }

    public int allocate(int quadCount) {
        int wanted = segmentsFor(quadCount);
        if (wanted == 0) {
            return NO_SEGMENT;
        }

        for (int index = 0; index < free.size(); index++) {
            long candidate = free.getLong(index);
            int lengthSegments = lengthSegments(candidate);
            if (lengthSegments < wanted) {
                continue;
            }

            int start = start(candidate);
            if (lengthSegments == wanted) {
                free.removeLong(index);
            } else {
                free.set(index, range(start + wanted, lengthSegments - wanted));
            }

            usedSegmentCount += wanted;
            return start;
        }

        return NO_SEGMENT;
    }

    public int replace(int start, int oldQuadCount, int quadCount) {
        free(start, oldQuadCount);
        int placed = allocate(quadCount);
        if (placed == NO_SEGMENT) {
            claim(start, segmentsFor(oldQuadCount));
        }

        return placed;
    }

    private void claim(int start, int lengthSegments) {
        if (lengthSegments == 0) {
            return;
        }

        for (int index = 0; index < free.size(); index++) {
            long run = free.getLong(index);
            int runStart = start(run);
            int runEnd = runStart + lengthSegments(run);
            if (runStart > start || start + lengthSegments > runEnd) {
                continue;
            }

            free.removeLong(index);
            int insert = index;
            if (start > runStart) {
                free.add(insert++, range(runStart, start - runStart));
            }

            if (start + lengthSegments < runEnd) {
                free.add(insert, range(start + lengthSegments, runEnd - start - lengthSegments));
            }

            usedSegmentCount += lengthSegments;
            return;
        }

        throw new IllegalStateException(
                "Segment range " + start + ".." + (start + lengthSegments) + " is not free to claim back.");
    }

    public void free(int start, int quadCount) {
        int lengthSegments = segmentsFor(quadCount);
        if (lengthSegments == 0) {
            return;
        }

        if (start < 0 || start + lengthSegments > segmentCount) {
            throw new IllegalArgumentException(
                    "Segment range " + start + ".." + (start + lengthSegments) + " is outside an arena of " + segmentCount + " segments.");
        }

        int index = insertionPoint(start);
        free.add(index, range(start, lengthSegments));
        usedSegmentCount -= lengthSegments;

        if (index + 1 < free.size()) {
            mergeWithNext(index);
        }

        if (index > 0) {
            mergeWithNext(index - 1);
        }
    }

    private int insertionPoint(int start) {
        for (int index = 0; index < free.size(); index++) {
            if (start(free.getLong(index)) > start) {
                return index;
            }
        }

        return free.size();
    }

    private void mergeWithNext(int index) {
        long left = free.getLong(index);
        long right = free.getLong(index + 1);

        if (start(left) + lengthSegments(left) == start(right)) {
            free.set(index, range(start(left), lengthSegments(left) + lengthSegments(right)));
            free.removeLong(index + 1);
        }
    }

    private static long range(int start, int lengthSegments) {
        return ((long) start << START_SHIFT) | (lengthSegments & LENGTH_MASK);
    }

    private static int start(long range) {
        return (int) (range >>> START_SHIFT);
    }

    private static int lengthSegments(long range) {
        return (int) (range & LENGTH_MASK);
    }
}
