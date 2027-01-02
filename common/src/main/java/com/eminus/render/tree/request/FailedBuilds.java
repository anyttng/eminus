package com.eminus.render.tree.request;

import java.util.ArrayList;
import java.util.List;

import com.eminus.Eminus;
import com.eminus.cell.CellKey;
import com.eminus.render.tree.node.TreeNode;

public final class FailedBuilds {
    public static final int ATTEMPT_COUNT = 3;

    public static final long RETRY_NANOS = 1_000_000_000L;

    private final List<TreeNode> nodes = new ArrayList<>();
    private final long retryNanos;
    private long retryAtNanos;

    public FailedBuilds(long retryNanos) {
        this.retryNanos = retryNanos;
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public boolean tryAdd(TreeNode node, int failureCount, long nowNanos) {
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

    public boolean isDue(long nowNanos) {
        return !nodes.isEmpty() && nowNanos - retryAtNanos >= 0;
    }

    public List<TreeNode> take() {
        List<TreeNode> taken = List.copyOf(nodes);
        nodes.clear();
        return taken;
    }
}
