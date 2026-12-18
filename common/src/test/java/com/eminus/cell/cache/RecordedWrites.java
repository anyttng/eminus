package com.eminus.cell.cache;

import java.util.concurrent.atomic.AtomicInteger;

import com.eminus.store.StoreException;

public final class RecordedWrites implements WriteLatch.Report {
    private final AtomicInteger firstFailures = new AtomicInteger();
    private final AtomicInteger latches = new AtomicInteger();
    private final AtomicInteger dropAnnouncements = new AtomicInteger();
    private final AtomicInteger recoveries = new AtomicInteger();
    private final AtomicInteger failingCloses = new AtomicInteger();
    private final AtomicInteger droppedCells = new AtomicInteger();

    @Override
    public void firstFailure(long key, StoreException failure) {
        firstFailures.incrementAndGet();
    }

    @Override
    public void latched(int failureCount) {
        latches.incrementAndGet();
    }

    @Override
    public void dropping(int cap) {
        dropAnnouncements.incrementAndGet();
    }

    @Override
    public void recovered(int dropped) {
        recoveries.incrementAndGet();
        droppedCells.set(dropped);
    }

    @Override
    public void stillFailing(int dropped) {
        failingCloses.incrementAndGet();
        droppedCells.set(dropped);
    }

    public int getFirstFailureCount() {
        return firstFailures.get();
    }

    public int getLatchCount() {
        return latches.get();
    }

    public int getDropAnnouncementCount() {
        return dropAnnouncements.get();
    }

    public int getRecoveryCount() {
        return recoveries.get();
    }

    public int getFailingCloseCount() {
        return failingCloses.get();
    }

    public int getDroppedCellCount() {
        return droppedCells.get();
    }
}
