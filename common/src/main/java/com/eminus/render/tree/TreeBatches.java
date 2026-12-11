package com.eminus.render.tree;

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

    boolean isWaiting() {
        return published.get() != null;
    }

    boolean isChangeWaiting() {
        TreeBatch waiting = published.get();
        return waiting != null && !waiting.isRevisionOnly();
    }

    boolean tryOffer(TreeBatch batch) {
        return published.compareAndSet(null, batch);
    }
}
