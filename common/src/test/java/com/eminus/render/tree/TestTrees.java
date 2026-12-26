package com.eminus.render.tree;

import java.util.concurrent.TimeUnit;

final class TestTrees {
    static final long PAST_THE_SHORT_RETRY_MILLIS = 100L;

    private static final long SHORT_RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(20L);
    private static final int EVERY_MODEL = Integer.MAX_VALUE;

    static TreeManager start(TreeBuilds builds, TreeExtent extent) {
        return start(builds, extent, NodeTable.CAPACITY);
    }

    static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity) {
        return start(builds, extent, capacity, FailedBuilds.RETRY_NANOS);
    }

    static TreeManager startWithShortRetry(TreeBuilds builds, TreeExtent extent) {
        return start(builds, extent, NodeTable.CAPACITY, SHORT_RETRY_NANOS);
    }

    private static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity, long retryNanos) {
        TreeManager manager = TreeManager.start(builds, extent, capacity, retryNanos);
        manager.modelsCovered(EVERY_MODEL);
        return manager;
    }

    private TestTrees() {
    }
}
