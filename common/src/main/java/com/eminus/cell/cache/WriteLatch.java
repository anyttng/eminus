package com.eminus.cell.cache;

import java.util.function.LongSupplier;

import com.eminus.store.StoreException;

public final class WriteLatch {
    public static final int FAILURE_THRESHOLD = 8;
    public static final long PROBE_MILLIS = 60_000L;
    public static final int MAX_HELD_DIRTY = 1024;

    public interface Report {
        void firstFailure(long key, StoreException failure);

        void latched(int failureCount);

        void dropping(int cap);

        void recovered(int dropped);

        void stillFailing(int dropped);
    }

    private final LongSupplier clock;
    private final Report report;

    private volatile boolean isLatched;
    private int failureCount;
    private long probeAtMillis;
    private int dropped;
    private boolean hasEverDropped;
    private boolean isRecovered;

    WriteLatch(LongSupplier clock, Report report) {
        this.clock = clock;
        this.report = report;
    }

    boolean isLatched() {
        return isLatched;
    }

    synchronized boolean tryClaimWrite() {
        if (!isLatched) {
            return true;
        }

        long now = clock.getAsLong();
        if (now < probeAtMillis) {
            return false;
        }

        probeAtMillis = now + PROBE_MILLIS;
        return true;
    }

    synchronized void succeeded() {
        failureCount = 0;
        if (!isLatched) {
            return;
        }

        isLatched = false;
        isRecovered = true;
        report.recovered(dropped);
        dropped = 0;
    }

    synchronized void failed(long key, StoreException failure) {
        if (isLatched) {
            return;
        }

        failureCount++;
        if (failureCount == 1) {
            report.firstFailure(key, failure);
        }

        if (failureCount >= FAILURE_THRESHOLD) {
            isLatched = true;
            probeAtMillis = clock.getAsLong() + PROBE_MILLIS;
            report.latched(failureCount);
        }
    }

    synchronized boolean isProbeDue() {
        return isLatched && clock.getAsLong() >= probeAtMillis;
    }

    synchronized void probeNow() {
        probeAtMillis = clock.getAsLong();
    }

    synchronized boolean tryTakeRecovered() {
        boolean isTaken = isRecovered;
        isRecovered = false;
        return isTaken;
    }

    synchronized void dropped(int count) {
        if (dropped == 0) {
            report.dropping(MAX_HELD_DIRTY);
        }

        dropped += count;
        hasEverDropped = true;
    }

    synchronized boolean tryFinishFlush() {
        if (isLatched) {
            report.stillFailing(dropped);
        }

        return !hasEverDropped;
    }
}
