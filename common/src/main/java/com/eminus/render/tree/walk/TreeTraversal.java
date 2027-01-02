package com.eminus.render.tree.walk;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FarDistance;
import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.output.FrontState;
import com.eminus.render.tree.output.RenderList;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.CellBox;
import com.eminus.render.tree.view.ChildDemand;
import com.eminus.render.tree.view.NearFieldCells;
import com.eminus.render.tree.view.ProjectedSize;
import com.eminus.render.tree.view.TreeHorizon;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import org.joml.FrustumIntersection;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class TreeTraversal {
    private static final Comparator<Candidate> LARGEST_FIRST =
            (first, second) -> Float.compare(second.sizePixels(), first.sizePixels());
    private static final Comparator<Candidate> UNDRAWN_FIRST = Comparator.comparing(Candidate::isDrawnByGame);
    private static final Comparator<Candidate> NEAREST_COLUMN_FIRST = UNDRAWN_FIRST
            .thenComparing((first, second) -> Float.compare(second.columnSizePixels(), first.columnSizePixels()))
            .thenComparing(LARGEST_FIRST);
    private static final Comparator<Candidate> CENTER_FIRST = UNDRAWN_FIRST
            .thenComparingDouble(Candidate::angleRadians).thenComparing(LARGEST_FIRST);
    private static final float SCREEN_CENTER = 0.5F;
    private static final int UNSERVED = -1;

    private final NodeTable nodes;
    private final TreeExtent extent;
    private final TreeHorizon horizon;
    private final FrustumIntersection frustum = new FrustumIntersection();
    private final CellBox box = new CellBox();
    private final Vector3f axis = new Vector3f();
    private final List<TreeNode> current = new ArrayList<>();
    private final List<TreeNode> next = new ArrayList<>();
    private final List<MeshSummary> drawn = new ArrayList<>();
    private final LongOpenHashSet drawnKeys = new LongOpenHashSet();
    private final LongOpenHashSet descendedKeys = new LongOpenHashSet();
    private final LongOpenHashSet waitingKeys = new LongOpenHashSet();
    private final List<MeshSummary> outOfViewDrawn = new ArrayList<>();
    private final LongOpenHashSet outOfViewDrawnKeys = new LongOpenHashSet();
    private final LongOpenHashSet outOfViewDescendedKeys = new LongOpenHashSet();
    private final LongOpenHashSet outOfViewWaitingKeys = new LongOpenHashSet();
    private final List<TreeNode> outside = new ArrayList<>();
    private final List<Candidate> candidates = new ArrayList<>();
    private final List<TreeNode> requested = new ArrayList<>();
    private final FloatArrayList requestedPriorities = new FloatArrayList();
    private final List<TreeNode> outOfViewRequested = new ArrayList<>();
    private final FloatArrayList outOfViewSizes = new FloatArrayList();
    private final List<TreeNode> rebuilds = new ArrayList<>();
    private final List<TreeNode> drawnWithArrivals = new ArrayList<>();
    private final List<TreeNode> drawnWithMesh = new ArrayList<>();
    private final PendingColumns pending = new PendingColumns();
    private final PendingColumns pendingOutOfView = new PendingColumns();
    private final ArrivalFront front = new ArrivalFront();
    private final TreeBorders borders = new TreeBorders(drawnKeys, outOfViewDrawnKeys, descendedKeys,
            outOfViewDescendedKeys, waitingKeys, outOfViewWaitingKeys);

    private boolean isStarved;
    private boolean isListing;
    private int hiddenBehind;
    private int hiddenUnder;
    private int hiddenUnderOutOfView;

    private record Candidate(TreeNode node, float sizePixels, float angleRadians, float columnSizePixels,
            boolean isDrawnByGame) {
    }

    private enum Hiding {
        NONE,
        UNDER,
        UNDER_OUT_OF_VIEW,
        OVER,
        BEHIND
    }

    public TreeTraversal(NodeTable nodes, TreeExtent extent, TreeHorizon horizon) {
        this.nodes = nodes;
        this.extent = extent;
        this.horizon = horizon;
    }

    public void walk(Collection<TreeNode> roots, CameraFrame camera, int budget, int outOfViewBudget, long walk) {
        begin(roots, camera);
        double farBlocks = (double) camera.farCells() * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
        visitAll(camera, farBlocks, walk);
        if (!camera.isUnderPressure()) {
            request(camera, farBlocks, budget, outOfViewBudget);
        }
    }

    private void begin(Collection<TreeNode> roots, CameraFrame camera) {
        frustum.set(camera.viewProjection());
        camera.viewProjection().frustumRayDir(SCREEN_CENTER, SCREEN_CENTER, axis).normalize();
        current.clear();
        current.addAll(roots);
        drawn.clear();
        drawnKeys.clear();
        descendedKeys.clear();
        waitingKeys.clear();
        outside.clear();
        candidates.clear();
        requested.clear();
        requestedPriorities.clear();
        outOfViewRequested.clear();
        outOfViewSizes.clear();
        rebuilds.clear();
        drawnWithArrivals.clear();
        drawnWithMesh.clear();
        pending.clear();
        pendingOutOfView.clear();
        front.begin(camera.eyeX(), camera.eyeZ(), (double) camera.farCells() * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL
                - DetailLevel.blocksPerCell(DetailLevel.MAX), camera.nearField(), extent.frame());
        isStarved = false;
    }

    private void visitAll(CameraFrame camera, double farBlocks, long walk) {
        while (!current.isEmpty()) {
            next.clear();

            for (TreeNode node : current) {
                visit(node, camera, farBlocks, walk);
            }

            current.clear();
            current.addAll(next);
        }
    }

    private void request(CameraFrame camera, double farBlocks, int budget, int outOfViewBudget) {
        isStarved = hand(candidates, budget, requested, requestedPriorities, camera, camera.inViewPixelsPerBlock(),
                camera.isZoomed()) == UNSERVED;
        int outOfViewLeft = outOfViewBudget - requested.size();
        if (!isStarved && outOfViewLeft > 0) {
            requestOutOfView(camera, farBlocks, outOfViewLeft);
        }
    }

    public RenderList list(CameraFrame camera) {
        listOutside(camera);
        List<MeshSummary> meshes = uncovered();
        for (MeshSummary mesh : meshes) {
            front.shown(mesh.key());
        }

        for (TreeNode node : drawnWithArrivals) {
            if (isListed(node)) {
                node.shown();
            }
        }

        long nowNanos = System.nanoTime();
        for (TreeNode node : drawnWithMesh) {
            if (isListed(node)) {
                node.shownAt(nowNanos);
            }
        }

        front.finish();
        return new RenderList(List.copyOf(meshes), borders.of(meshes), camera);
    }

    private boolean isListed(TreeNode node) {
        return drawnKeys.contains(node.getKey()) || outOfViewDrawnKeys.contains(node.getKey());
    }

    private void listOutside(CameraFrame camera) {
        outOfViewDrawn.clear();
        outOfViewDrawnKeys.clear();
        outOfViewDescendedKeys.clear();
        outOfViewWaitingKeys.clear();
        double farBlocks = (double) camera.farCells() * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
        current.clear();
        current.addAll(outside);
        isListing = true;

        while (!current.isEmpty()) {
            next.clear();

            for (TreeNode node : current) {
                listOutOfView(node, camera, farBlocks);
            }

            current.clear();
            current.addAll(next);
        }

        isListing = false;
    }

    private List<MeshSummary> uncovered() {
        hiddenBehind = 0;
        hiddenUnder = 0;
        hiddenUnderOutOfView = 0;
        List<MeshSummary> inView = new ArrayList<>(drawn);
        List<MeshSummary> outOfView = new ArrayList<>(outOfViewDrawn);
        boolean hasHidden;
        do {
            boolean hasHiddenInView = keepUncovered(inView, true);
            hasHidden = keepUncovered(outOfView, false) || hasHiddenInView;
        } while (hasHidden);

        List<MeshSummary> meshes = new ArrayList<>(inView.size() + outOfView.size());
        meshes.addAll(inView);
        meshes.addAll(outOfView);
        return meshes;
    }

    private boolean keepUncovered(List<MeshSummary> listed, boolean isInView) {
        int keptCount = 0;
        for (int index = 0; index < listed.size(); index++) {
            MeshSummary mesh = listed.get(index);
            Hiding hiding = hiding(mesh.key(), isInView);
            if (hiding == Hiding.NONE) {
                listed.set(keptCount++, mesh);
            } else {
                hide(mesh.key(), isInView, hiding);
            }
        }

        boolean hasHidden = keptCount < listed.size();
        listed.subList(keptCount, listed.size()).clear();
        return hasHidden;
    }

    private Hiding hiding(long key, boolean isInView) {
        boolean isShown = front.isShownLastWalk(key);
        boolean isUnderInView = pending.isUnderWaiting(extent.frame(), key);
        if (!isShown && (isUnderInView || pendingOutOfView.isUnderWaiting(extent.frame(), key))) {
            return isInView && !isUnderInView ? Hiding.UNDER_OUT_OF_VIEW : Hiding.UNDER;
        }

        PendingColumns ownView = isInView ? pending : pendingOutOfView;
        if (!isShown && ownView.isOverWaiting(extent.frame(), key)) {
            return Hiding.OVER;
        }

        return front.isHeldBack(key, isInView) ? Hiding.BEHIND : Hiding.NONE;
    }

    private void hide(long key, boolean isInView, Hiding hiding) {
        switch (hiding) {
            case UNDER -> hiddenUnder++;
            case UNDER_OUT_OF_VIEW -> {
                hiddenUnder++;
                hiddenUnderOutOfView++;
            }
            case BEHIND -> hiddenBehind++;
            case OVER, NONE -> {
            }
        }

        (isInView ? drawnKeys : outOfViewDrawnKeys).remove(key);
        (isInView ? waitingKeys : outOfViewWaitingKeys).add(key);
        (isInView ? pending : pendingOutOfView).waiting(extent.frame(), key);
        front.hidden(key, isInView);
    }

    // Reused by the next walk; consumed before it.
    public List<TreeNode> getRequested() {
        return requested;
    }

    public float getRequestedPriority(int index) {
        return requestedPriorities.getFloat(index);
    }

    // Reused by the next walk; consumed before it.
    public List<TreeNode> getOutOfViewRequested() {
        return outOfViewRequested;
    }

    public float getOutOfViewSizePixels(int index) {
        return outOfViewSizes.getFloat(index);
    }

    // Reused by the next walk; consumed before it.
    public List<TreeNode> getRebuilds() {
        return rebuilds;
    }

    public boolean isStarved() {
        return isStarved;
    }

    public int getWaitingInViewCount() {
        return front.getWaitingNearCount();
    }

    public int getArrivingInViewCount() {
        return front.getArrivingNearCount();
    }


    public FrontState front(long nowNanos) {
        return front.state(extent.frame(), hiddenBehind, hiddenUnder, hiddenUnderOutOfView, nowNanos);
    }

    @Nullable public TreeNode getFrontHolder() {
        return front.getHolder();
    }


    private void visit(TreeNode node, CameraFrame camera, double farBlocks, long walk) {
        box.set(extent.frame(), node.getKey(), camera);

        if (box.horizontalDistanceBlocks() > farBlocks) {
            return;
        }

        if (!box.isInFrustum(frustum)) {
            outside.add(node);
            return;
        }

        node.seen(walk);

        float sizePixels = ProjectedSize.of(box, camera.inViewPixelsPerBlock());
        float angle = camera.isZoomed() && sizePixels != ProjectedSize.CONTAINS_CAMERA ? (float) box.angleRadians(axis) : 0.0F;
        float columnSizePixels = ProjectedSize.ofColumn(box, camera.inViewPixelsPerBlock());
        if (isRefining(node, sizePixels, camera)) {
            if (node.missingOctants() != OccupancyMask.EMPTY) {
                candidates.add(candidate(node, sizePixels, angle, columnSizePixels, camera));
            }

            keepChildren(node, walk);
            if (isGivingWay(node, camera)) {
                node.gaveWay(true);
                node.markDescended();
                descendedKeys.add(node.getKey());
                descend(node);
                return;
            }
        } else if (isPrefetching(node, sizePixels, camera, farBlocks)) {
            if (node.missingOctants() != OccupancyMask.EMPTY) {
                candidates.add(candidate(node, sizePixels, angle, columnSizePixels, camera));
            }

            keepChildren(node, walk);
        }

        node.gaveWay(false);
        draw(node);
    }

    private boolean isPrefetching(TreeNode node, float sizePixels, CameraFrame camera, double farBlocks) {
        return node.getLevel() > extent.lowestLevel()
                && ChildDemand.isWanted(box, sizePixels, camera.subdivisionPixels(), farBlocks, horizon);
    }

    private boolean isGivingWay(TreeNode node, CameraFrame camera) {
        return node.getOccupancy() != OccupancyMask.EMPTY
                && (node.areChildrenReady() || (!camera.isUnderPressure() && !camera.isZoomed() && nodes.free() > 0
                        && !node.isChildStuck()));
    }

    private boolean isRefining(TreeNode node, float sizePixels, CameraFrame camera) {
        return node.getLevel() > extent.lowestLevel() && sizePixels > camera.subdivisionPixels()
                && ChildDemand.isWithinHorizon(box, horizon);
    }

    private void listOutOfView(TreeNode node, CameraFrame camera, double farBlocks) {
        box.set(extent.frame(), node.getKey(), camera);

        if (box.horizontalDistanceBlocks() > farBlocks) {
            return;
        }

        if (isRefining(node, ProjectedSize.of(box, camera.inViewPixelsPerBlock()), camera) && isGivingWay(node, camera)) {
            node.gaveWay(true);
            node.markDescended();
            outOfViewDescendedKeys.add(node.getKey());
            descend(node);
            return;
        }

        node.gaveWay(false);
        MeshSummary mesh = node.getMesh();
        if (mesh == null) {
            waiting(node.getKey(), node, node.isArriving());
            return;
        }

        queueRebuildIfStale(node);
        if (areChildrenStandingIn(node)) {
            node.markDescended();
            outOfViewDescendedKeys.add(node.getKey());
            descend(node);
            return;
        }

        outOfViewDrawnKeys.add(node.getKey());
        if (!mesh.isEmpty()) {
            outOfViewDrawn.add(mesh);
            drawnWithMesh.add(node);
        }

        if (node.hasArrivingOctants()) {
            drawnWithArrivals.add(node);
        }
    }

    private static void keepChildren(TreeNode node, long walk) {
        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            TreeNode child = node.getChild(octant);
            if (child != null) {
                child.seen(walk);
            }
        }
    }

    private void requestOutOfView(CameraFrame camera, double farBlocks, int budget) {
        candidates.clear();
        current.clear();
        current.addAll(outside);

        while (!current.isEmpty()) {
            next.clear();

            for (TreeNode node : current) {
                collectOutOfView(node, camera, farBlocks);
            }

            current.clear();
            current.addAll(next);
        }

        hand(candidates, budget, outOfViewRequested, outOfViewSizes, camera, camera.pixelsPerBlock(), false);
    }

    private void collectOutOfView(TreeNode node, CameraFrame camera, double farBlocks) {
        box.set(extent.frame(), node.getKey(), camera);

        if (box.horizontalDistanceBlocks() > farBlocks) {
            return;
        }

        float sizePixels = ProjectedSize.of(box, camera.pixelsPerBlock());
        if (node.getLevel() <= extent.lowestLevel()
                || !ChildDemand.isWanted(box, sizePixels, camera.subdivisionPixels(), farBlocks, horizon)) {
            return;
        }

        if (node.missingOctants() != OccupancyMask.EMPTY) {
            candidates.add(candidate(node, sizePixels, 0.0F, sizePixels, camera));
        }

        if (sizePixels <= camera.subdivisionPixels()) {
            return;
        }

        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            TreeNode child = node.getChild(octant);
            if (child != null) {
                next.add(child);
            }
        }
    }

    private Candidate candidate(TreeNode node, float sizePixels, float angleRadians, float columnSizePixels,
            CameraFrame camera) {
        return new Candidate(node, sizePixels, angleRadians, columnSizePixels,
                NearFieldCells.isDrawing(camera.nearField(), extent.frame(), node.getKey()));
    }

    private int hand(List<Candidate> from, int budget, List<TreeNode> into, FloatArrayList sizes, CameraFrame camera,
            float pixelsPerBlock, boolean isCenterFirst) {
        from.sort(isCenterFirst ? CENTER_FIRST : NEAREST_COLUMN_FIRST);
        int left = budget;

        for (Candidate candidate : from) {
            TreeNode parent = candidate.node();
            int missing = parent.missingOctants();
            float priority = isCenterFirst ? ProjectedSize.offAxis(candidate.sizePixels(), candidate.angleRadians())
                    : candidate.sizePixels();

            while (missing != 0 && left > 0) {
                int octant = Integer.numberOfTrailingZeros(missing);
                TreeNode child = nodes.child(parent, octant);
                if (child == null) {
                    return UNSERVED;
                }

                inheritEmptySinceIfUnshown(child, parent);
                into.add(child);
                sizes.add(priority);
                left = handGrandchildren(parent.grandchildren(octant), child, left - 1, into, sizes,
                        priority, camera, pixelsPerBlock);
                missing &= missing - 1;
            }

            if (missing != 0) {
                return UNSERVED;
            }
        }

        return left;
    }

    private int handGrandchildren(int occupied, TreeNode child, int budget, List<TreeNode> into, FloatArrayList sizes,
            float sizePixels, CameraFrame camera, float pixelsPerBlock) {
        box.set(extent.frame(), child.getKey(), camera);
        if (occupied == OccupancyMask.EMPTY || !isRefining(child, ProjectedSize.of(box, pixelsPerBlock), camera)) {
            return budget;
        }

        int left = budget;
        int remaining = occupied;
        while (remaining != 0 && left > 0) {
            TreeNode grandchild = nodes.child(child, Integer.numberOfTrailingZeros(remaining));
            if (grandchild == null) {
                return left;
            }

            inheritEmptySinceIfUnshown(grandchild, child);
            into.add(grandchild);
            sizes.add(sizePixels);
            left--;
            remaining &= remaining - 1;
        }

        return left;
    }

    private void inheritEmptySinceIfUnshown(TreeNode child, TreeNode parent) {
        if (!front.isShownNear(child.getKey())) {
            child.inheritEmptySince(parent);
        }
    }

    private void descend(TreeNode node) {
        int occupied = node.getOccupancy();

        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            if (!OccupancyMask.isSet(occupied, octant)) {
                continue;
            }

            TreeNode child = node.getChild(octant);
            if (child == null) {
                waiting(CellKey.child(node.getKey(), octant), null, node.isOctantArriving(octant));
            } else {
                next.add(child);
            }
        }
    }

    private void draw(TreeNode node) {
        MeshSummary mesh = node.getMesh();
        if (mesh == null) {
            waiting(node.getKey(), node, node.isArriving());
            return;
        }

        queueRebuildIfStale(node);
        if (areChildrenStandingIn(node)) {
            node.markDescended();
            descendedKeys.add(node.getKey());
            descend(node);
            return;
        }

        drawnKeys.add(node.getKey());
        if (!mesh.isEmpty()) {
            drawn.add(mesh);
            drawnWithMesh.add(node);
        }

        if (node.hasArrivingOctants()) {
            drawnWithArrivals.add(node);
        }
    }

    private void queueRebuildIfStale(TreeNode node) {
        if (node.isStale() && !node.isBuilding()) {
            rebuilds.add(node);
        }
    }

    private static boolean areChildrenStandingIn(TreeNode node) {
        return node.isStale() && node.areChildrenMeshed();
    }

    private void waiting(long key, @Nullable TreeNode node, boolean isArriving) {
        if (isListing) {
            outOfViewWaitingKeys.add(key);
            pendingOutOfView.waiting(extent.frame(), key);
            front.waitingOutside(key);
        } else {
            waitingKeys.add(key);
            pending.waiting(extent.frame(), key);
            front.waiting(key, node, isArriving);
        }
    }
}
