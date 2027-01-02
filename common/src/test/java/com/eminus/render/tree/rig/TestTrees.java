package com.eminus.render.tree.rig;

import java.util.concurrent.TimeUnit;

import com.eminus.render.tree.TreeManager;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.request.FailedBuilds;
import com.eminus.render.tree.request.TreeBuilds;

public final class TestTrees {
    public static final long PAST_THE_SHORT_RETRY_MILLIS = 100L;

    private static final long SHORT_RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(20L);
    private static final int EVERY_MODEL = Integer.MAX_VALUE;

    public static TreeManager start(TreeBuilds builds, TreeExtent extent) {
        return start(builds, extent, NodeTable.CAPACITY);
    }

    public static TreeManager start(TreeBuilds builds, TreeExtent extent, int capacity) {
        return start(builds, extent, capacity, FailedBuilds.RETRY_NANOS);
    }

    public static TreeManager startWithShortRetry(TreeBuilds builds, TreeExtent extent) {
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
