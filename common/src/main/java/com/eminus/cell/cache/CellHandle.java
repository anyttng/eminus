package com.eminus.cell.cache;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.LongSupplier;

import com.eminus.cell.Cell;
import com.eminus.store.CellRecord;
import com.eminus.store.CellStore;
import com.eminus.store.StoreException;

import org.jspecify.annotations.Nullable;

public final class CellHandle {
    public static final long DIRTY_CAP_MILLIS = 30_000L;
    public static final long RETRY_MILLIS = 5_000L;

    private static final long NO_RETRY = 0L;

    private final long key;
    private final LongSupplier clock;
    private final WriteLatch latch;
    private final ReentrantLock cellLock = new ReentrantLock();
    private final ReentrantLock saveLock = new ReentrantLock();

    private @Nullable Cell cell;
    private @Nullable Throwable loadFailure;
    private int referenceCount;
    private volatile boolean isDirty;
    private long changeCount;
    private volatile long dirtySinceMillis;
    private boolean isQueued;
    private long retryAtMillis = NO_RETRY;

    CellHandle(long key, LongSupplier clock, WriteLatch latch) {
        this.key = key;
        this.clock = clock;
        this.latch = latch;
    }

    public long getKey() {
        return key;
    }

    public <T> T withCell(Function<Cell, T> action) {
        Cell loaded = awaitLoaded();
        cellLock.lock();

        try {
            return action.apply(loaded);
        } finally {
            cellLock.unlock();
        }
    }

    public synchronized void markDirty() {
        changeCount++;
        if (isDirty) {
            return;
        }

        isDirty = true;
        dirtySinceMillis = clock.getAsLong();
    }

    public boolean isDirty() {
        return isDirty;
    }

    public void save(CellStore store) {
        saveLock.lock();

        try {
            Cell loaded;
            long encoded;
            synchronized (this) {
                if (!isDirty || cell == null) {
                    return;
                }

                loaded = cell;
                encoded = changeCount;
            }

            if (!latch.tryClaimWrite()) {
                return;
            }

            try {
                writeEncoded(store, loaded);
                saved(encoded);
                latch.succeeded();
            } catch (StoreException failure) {
                failed();
                latch.failed(key, failure);
            }
        } finally {
            unqueue();
            saveLock.unlock();
        }
    }

    private void writeEncoded(CellStore store, Cell loaded) {
        int occupancy;
        byte[] record;

        cellLock.lock();
        try {
            occupancy = loaded.getOccupancy();
            record = CellRecord.encode(loaded);
        } finally {
            cellLock.unlock();
        }

        store.write(key, occupancy, record);
    }

    private synchronized void saved(long encoded) {
        retryAtMillis = NO_RETRY;
        if (changeCount == encoded) {
            isDirty = false;
        } else {
            dirtySinceMillis = clock.getAsLong();
        }
    }

    private synchronized void failed() {
        retryAtMillis = clock.getAsLong() + RETRY_MILLIS;
    }

    synchronized void discard() {
        isDirty = false;
    }

    long getDirtySinceMillis() {
        return dirtySinceMillis;
    }

    private synchronized void unqueue() {
        isQueued = false;
    }

    synchronized void publish(Cell loaded) {
        cell = loaded;
        notifyAll();
    }

    synchronized void fail(Throwable failure) {
        loadFailure = failure;
        notifyAll();
    }

    synchronized Cell awaitLoaded() {
        while (cell == null) {
            if (loadFailure != null) {
                throw new StoreException("Cell " + key + " could not be read.", loadFailure);
            }

            try {
                wait();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for cell " + key + " to load.");
            }
        }

        return cell;
    }

    synchronized boolean tryClaimQueue() {
        if (isQueued || !isDirty) {
            return false;
        }

        isQueued = true;
        return true;
    }

    synchronized boolean tryClaimDue() {
        if (isQueued || !isDirty) {
            return false;
        }

        long now = clock.getAsLong();
        boolean isDue = retryAtMillis == NO_RETRY ? now - dirtySinceMillis >= DIRTY_CAP_MILLIS : now >= retryAtMillis;
        if (!isDue) {
            return false;
        }

        isQueued = true;
        return true;
    }

    int getReferenceCount() {
        return referenceCount;
    }

    void acquire() {
        referenceCount++;
    }

    int release() {
        if (referenceCount == 0) {
            throw new IllegalStateException("Cell " + key + " was released more often than opened.");
        }

        return --referenceCount;
    }
}
