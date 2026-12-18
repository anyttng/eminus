package com.eminus.ingest;

import java.util.concurrent.atomic.AtomicInteger;

final class WholeChunkIngest {
    private final AtomicInteger remaining;
    private volatile boolean hasFailed;

    WholeChunkIngest(int sectionCount) {
        remaining = new AtomicInteger(sectionCount);
    }

    boolean tryFinishSection(boolean isMerged) {
        if (!isMerged) {
            hasFailed = true;
        }

        return remaining.decrementAndGet() == 0 && !hasFailed;
    }
}
