package com.eminus.render.tree;

import java.util.ArrayList;
import java.util.List;

import com.eminus.Eminus;
import com.eminus.cell.CellKey;

final class FailedBuilds {
    static final int ATTEMPT_COUNT = 3;

    static final long RETRY_NANOS = 1_000_000_000L;

    private final List<TreeNode> nodes = new ArrayList<>();
    private final long retryNanos;
    private long retryAtNanos;

    FailedBuilds(long retryNanos) {
        this.retryNanos = retryNanos;
    }

    boolean isEmpty() {
        return nodes.isEmpty();
    }

    boolean tryAdd(TreeNode node, int failureCount, long nowNanos) {
        if (failureCount >= ATTEMPT_COUNT) {
            long key = node.getKey();
            Eminus.LOGGER.warn("Meshing cell {} at level {} ({}, {}, {}) failed {} times, so the tree asks for it "
                    + "again only once it changes", key, CellKey.level(key), CellKey.x(key), CellKey.y(key),
                    CellKey.z(key), failureCount);
            return false;
        }

        if (nodes.isEmpty()) {
            retryAtNanos = nowNanos + retryNanos;
        }

        nodes.add(node);
        return true;
    }

    boolean isDue(long nowNanos) {
        return !nodes.isEmpty() && nowNanos - retryAtNanos >= 0;
    }

    List<TreeNode> take() {
        List<TreeNode> taken = List.copyOf(nodes);
        nodes.clear();
        return taken;
    }
}
