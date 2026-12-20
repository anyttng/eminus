package com.eminus.render.tree;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.eminus.cell.cache.CellHandle;

import org.jspecify.annotations.Nullable;

final class FakeBuilds implements TreeBuilds {
    record Call(long key, @Nullable CellHandle handle, int referenceCount, long request, float priority,
            boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
    }

    record Release(CellHandle handle, int referenceCount) {
    }

    record Lead(long key, long request) {
    }

    static final String STAGED_THROW = "A throw the test staged.";

    private static final long AWAIT_MILLIS = 10_000L;

    private final BlockingQueue<Call> calls = new LinkedBlockingQueue<>();
    private final BlockingQueue<Release> releases = new LinkedBlockingQueue<>();
    private final BlockingQueue<Lead> leads = new LinkedBlockingQueue<>();

    private final AtomicBoolean shouldThrowOnBuild = new AtomicBoolean();
    private final AtomicBoolean shouldThrowOnBacklog = new AtomicBoolean();

    private volatile int backlog;
    private volatile boolean isUrgent;

    @Override
    public void build(long key, @Nullable CellHandle handle, int referenceCount, long request, float priority,
            boolean isFirstMesh, long waitingSinceNanos, boolean isDrawnByGame) {
        if (shouldThrowOnBuild.getAndSet(false)) {
            throw new IllegalStateException(STAGED_THROW);
        }

        calls.add(new Call(key, handle, referenceCount, request, priority, isFirstMesh, waitingSinceNanos,
                isDrawnByGame));
    }

    @Override
    public void release(CellHandle handle, int referenceCount) {
        releases.add(new Release(handle, referenceCount));
    }

    @Override
    public int getBacklog() {
        if (shouldThrowOnBacklog.getAndSet(false)) {
            throw new IllegalStateException(STAGED_THROW);
        }

        return backlog;
    }

    @Override
    public void leadBuild(long key, long request) {
        leads.add(new Lead(key, request));
    }

    @Override
    public void urgent(boolean isUrgent) {
        this.isUrgent = isUrgent;
    }

    boolean isUrgent() {
        return isUrgent;
    }

    void backlog(int queued) {
        backlog = queued;
    }

    void throwOnTheNextBuild() {
        shouldThrowOnBuild.set(true);
    }

    void throwOnTheNextBacklog() {
        shouldThrowOnBacklog.set(true);
    }

    Call take() {
        return await(calls, "build request");
    }

    Release takeRelease() {
        return await(releases, "release");
    }

    Lead takeLead() {
        return await(leads, "lead");
    }

    List<Release> drainReleases() {
        List<Release> drained = new ArrayList<>();
        releases.drainTo(drained);
        return drained;
    }

    boolean isIdle() {
        return calls.isEmpty();
    }

    private static <T> T await(BlockingQueue<T> queue, String what) {
        T taken;

        try {
            taken = queue.poll(AWAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for a " + what + ".");
        }

        if (taken == null) {
            throw new IllegalStateException("No " + what + " arrived within " + AWAIT_MILLIS + " ms.");
        }

        return taken;
    }
}
