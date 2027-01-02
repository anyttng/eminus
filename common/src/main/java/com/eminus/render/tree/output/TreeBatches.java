package com.eminus.render.tree.output;

import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;

public final class TreeBatches {
    private final AtomicReference<TreeBatch> published = new AtomicReference<>();

    public @Nullable TreeBatch getPublished() {
        return published.get();
    }

    public @Nullable TreeBatch take() {
        return published.getAndSet(null);
    }

    public boolean isWaiting() {
        return published.get() != null;
    }

    public boolean isChangeWaiting() {
        TreeBatch waiting = published.get();
        return waiting != null && !waiting.isRevisionOnly();
    }

    public boolean tryOffer(TreeBatch batch) {
        return published.compareAndSet(null, batch);
    }
}
