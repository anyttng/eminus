package com.eminus.render.tree.output;

import java.util.List;

public record TreeState(
        long walkCount,
        int nodeCount,
        int freeNodeCount,
        int drawnMeshCount,
        int buildBacklog,
        int buildingNodeCount,
        int revisingNodeCount,
        int lastRequested,
        boolean isStarved,
        boolean isWalkPending,
        boolean isBatchWaiting,
        long pressureEvictionCount,
        boolean isSettled,
        int waitingInView,
        int arrivingInView,
        FrontState front,
        List<LevelState> levels) {
}
