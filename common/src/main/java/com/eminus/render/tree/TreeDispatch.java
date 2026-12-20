package com.eminus.render.tree;

import com.eminus.cell.cache.CellHandle;
import com.eminus.handoff.NearField;

import org.jspecify.annotations.Nullable;

final class TreeDispatch {
    private final TreeBuilds builds;
    private final TreeExtent extent;
    private final CellBox box = new CellBox();

    private NearField nearField = NearField.NONE;
    private long requestCount;
    private int refinementCount;
    private int outOfViewRefinementCount;

    TreeDispatch(TreeBuilds builds, TreeExtent extent) {
        this.builds = builds;
        this.extent = extent;
    }

    void frame(NearField field) {
        nearField = field;
    }

    int budget(int free) {
        return Math.min(RequestBudget.perWalk(refinementCount), free);
    }

    int outOfViewBudget(int free) {
        return Math.min(RequestBudget.perWalk(refinementCount + outOfViewRefinementCount), free);
    }

    int inFlight() {
        return refinementCount + outOfViewRefinementCount;
    }

    boolean isRefining() {
        return refinementCount > 0;
    }

    float priority(TreeNode node, @Nullable CameraFrame camera) {
        return camera == null
                ? ProjectedSize.UNKNOWN
                : ProjectedSize.of(box.set(extent.frame(), node.getKey(), camera), camera.pixelsPerBlock());
    }

    void build(TreeNode node, float priority, boolean isOutOfView) {
        boolean isCounted = node.isBuilding() ? node.isCountedBuild() : !node.isRoot() && node.getMesh() == null;
        if (isCounted && !node.isBuilding()) {
            countRefinement(isOutOfView);
        }

        startBuild(node, priority, isOutOfView, isCounted);
    }

    private void countRefinement(boolean isOutOfView) {
        if (isOutOfView) {
            outOfViewRefinementCount++;
        } else {
            refinementCount++;
        }
    }

    private void startBuild(TreeNode node, float priority, boolean isOutOfView, boolean isCounted) {
        CellHandle handle = node.getPending();
        int referenceCount = node.getPendingReferenceCount();
        long request = ++requestCount;
        boolean isFirstMesh = node.getMesh() == null;
        node.clearPending();
        node.startBuild(request, isOutOfView, isCounted);
        builds.build(node.getKey(), handle, referenceCount, request, priority, isFirstMesh,
                isFirstMesh ? node.getEmptySinceNanos() : System.nanoTime(),
                NearFieldCells.isDrawing(nearField, extent.frame(), node.getKey()));
    }

    void settle(TreeNode node) {
        if (!node.isCountedBuild()) {
            return;
        }

        if (node.isOutOfViewBuild()) {
            outOfViewRefinementCount--;
        } else {
            refinementCount--;
        }
    }
}
