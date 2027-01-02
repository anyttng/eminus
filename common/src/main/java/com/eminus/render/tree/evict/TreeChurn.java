package com.eminus.render.tree.evict;

import java.util.LinkedHashMap;
import java.util.Map;

import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.node.TreeRoots;
import com.eminus.render.tree.view.TreeHorizon;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public final class TreeChurn {
    public static final String REQUESTED_AGAIN = "requested_again";
    static final String FIRST_BUILDS = "first_builds";
    static final String EVICTED_UNWANTED = "evicted_unwanted";
    public static final String EVICTED_FAR = "evicted_far";
    static final String REMEMBERED = "remembered";
    static final String NODES = "nodes";
    static final String CAPACITY = "capacity";
    public static final String HORIZON = "horizon";
    static final String HORIZON_LOCKED = "horizon_locked";
    static final long UNBOUNDED_HORIZON = -1L;

    private static final double FORGET_BLOCKS_SQUARED = (double) TreeRoots.MOVE_BLOCKS * TreeRoots.MOVE_BLOCKS;

    private final LongOpenHashSet evictedBuilt = new LongOpenHashSet();

    private long requestedAgain;
    private long firstBuildCount;
    private long evictedUnwanted;
    private long evictedFar;
    private boolean isAnchored;
    private double anchorX;
    private double anchorZ;

    public void requested(TreeNode node) {
        if (evictedBuilt.remove(node.getKey())) {
            requestedAgain++;
        } else {
            firstBuildCount++;
        }
    }

    public void removed(TreeNode node) {
        if (node.getMesh() != null) {
            evictedBuilt.add(node.getKey());
        }
    }

    public void evicted(boolean isUnwanted) {
        if (isUnwanted) {
            evictedUnwanted++;
        } else {
            evictedFar++;
        }
    }

    public void moved(double eyeX, double eyeZ) {
        double dx = eyeX - anchorX;
        double dz = eyeZ - anchorZ;
        if (!isAnchored || dx * dx + dz * dz >= FORGET_BLOCKS_SQUARED) {
            isAnchored = true;
            anchorX = eyeX;
            anchorZ = eyeZ;
            evictedBuilt.clear();
        }
    }

    public Map<String, Long> reading(int nodeCount, int capacity, TreeHorizon horizon) {
        Map<String, Long> reading = new LinkedHashMap<>();
        reading.put(REQUESTED_AGAIN, requestedAgain);
        reading.put(FIRST_BUILDS, firstBuildCount);
        reading.put(EVICTED_UNWANTED, evictedUnwanted);
        reading.put(EVICTED_FAR, evictedFar);
        reading.put(REMEMBERED, (long) evictedBuilt.size());
        reading.put(NODES, (long) nodeCount);
        reading.put(CAPACITY, (long) capacity);
        reading.put(HORIZON, horizon.getHorizon() == TreeHorizon.UNBOUNDED
                ? UNBOUNDED_HORIZON : Math.round(horizon.getHorizon()));
        reading.put(HORIZON_LOCKED, horizon.isLocked() ? 1L : 0L);
        return reading;
    }
}
