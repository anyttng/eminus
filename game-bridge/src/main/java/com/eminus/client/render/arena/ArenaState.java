package com.eminus.client.render.arena;

public record ArenaState(
        long bytes,
        long committedBytes,
        long pageBytes,
        int segmentCount,
        int meshCount,
        int usedSegmentCount,
        int freeSegmentCount,
        int largestFreeRunSegments,
        int freeRunCount,
        long refusalCount,
        boolean isUnderPressure) {
}
