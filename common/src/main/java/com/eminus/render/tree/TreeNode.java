package com.eminus.render.tree;

import com.eminus.cell.CellKey;
import com.eminus.cell.OccupancyMask;
import com.eminus.cell.cache.CellHandle;
import com.eminus.mesh.MeshSummary;

import org.jspecify.annotations.Nullable;

public final class TreeNode {
    static final int NO_OCTANT = -1;

    private final long key;
    private final int level;
    private final @Nullable TreeNode parent;
    private final int octant;

    private @Nullable TreeNode @Nullable [] children;
    private @Nullable MeshSummary mesh;
    private @Nullable CellHandle pending;
    private int pendingReferenceCount;
    private int requestedOctants;
    private int arrivedOctants;
    private int occupancy = OccupancyMask.EMPTY;
    private long occupancySequence;
    private boolean isOccupancyAhead;
    private int descendedOccupancy;
    private long lastSeen;
    private long request;
    private long dispatchedAtNanos;
    private long emptySinceNanos = System.nanoTime();
    private int failureCount;
    private boolean isBuilding;
    private boolean isOutOfViewBuild;
    private boolean isCountedBuild;
    private boolean isRebuildMarked;
    private boolean hasGivenWay;
    private boolean isStale;

    TreeNode(long key, @Nullable TreeNode parent, int octant) {
        this.key = key;
        this.level = CellKey.level(key);
        this.parent = parent;
        this.octant = octant;
    }

    static TreeNode root(long key) {
        return new TreeNode(key, null, NO_OCTANT);
    }

    public long getKey() {
        return key;
    }

    public int getLevel() {
        return level;
    }

    public @Nullable MeshSummary getMesh() {
        return mesh;
    }

    public boolean isRoot() {
        return parent == null;
    }

    @Nullable TreeNode getParent() {
        return parent;
    }

    int getOctant() {
        return octant;
    }

    int getOccupancy() {
        return mesh == null ? OccupancyMask.EMPTY : occupancy;
    }

    boolean tryChangeOccupancy(int occupied, long sequence) {
        if (sequence <= occupancySequence) {
            return false;
        }

        occupancySequence = sequence;
        isOccupancyAhead = isBuilding;
        boolean isChanged = occupied != occupancy;
        arrivedOctants = (arrivedOctants | meshedChildOctants()) & occupied;
        occupancy = occupied;
        return isChanged;
    }

    private int meshedChildOctants() {
        int meshed = OccupancyMask.EMPTY;
        for (int at = 0; at < OccupancyMask.OCTANT_COUNT; at++) {
            TreeNode child = getChild(at);
            if (child != null && child.mesh != null) {
                meshed = OccupancyMask.set(meshed, at);
            }
        }

        return meshed;
    }

    void shown() {
        if (mesh != null) {
            arrivedOctants |= mesh.occupancy() & occupancy;
        }
    }

    boolean hasArrivingOctants() {
        return (getOccupancy() & ~arrivedOctants) != OccupancyMask.EMPTY;
    }

    boolean isOctantArriving(int at) {
        return OccupancyMask.isSet(getOccupancy() & ~arrivedOctants, at);
    }

    boolean isArriving() {
        if (parent == null) {
            return false;
        }

        return parent.mesh == null ? parent.isArriving() : parent.isOctantArriving(octant);
    }

    int grandchildren(int octant) {
        return mesh == null ? OccupancyMask.EMPTY : OccupancyMask.grandchildren(mesh.grandchildren(), octant);
    }

    @Nullable TreeNode getChild(int at) {
        return children == null ? null : children[at];
    }

    int getRequestedOctants() {
        return requestedOctants;
    }

    int missingOctants() {
        return getOccupancy() & ~requestedOctants;
    }

    boolean areChildrenReady() {
        return areMeshedIn(readyOctants());
    }

    boolean isChildStuck() {
        int octants = readyOctants();
        for (int at = 0; at < OccupancyMask.OCTANT_COUNT; at++) {
            TreeNode child = OccupancyMask.isSet(octants, at) ? getChild(at) : null;
            if (child != null && child.mesh != null
                    && (child.occupancy == OccupancyMask.EMPTY || child.mesh.hasMissingColumns())) {
                return true;
            }
        }

        return false;
    }

    private int readyOctants() {
        int occupied = getOccupancy();
        return descendedOccupancy == OccupancyMask.EMPTY ? occupied : occupied & descendedOccupancy;
    }

    void markDescended() {
        int occupied = getOccupancy();
        if (areMeshedIn(occupied)) {
            descendedOccupancy = occupied;
        }
    }

    boolean areChildrenMeshed() {
        return areMeshedIn(getOccupancy());
    }

    private boolean areMeshedIn(int octants) {
        for (int at = 0; at < OccupancyMask.OCTANT_COUNT; at++) {
            if (!OccupancyMask.isSet(octants, at)) {
                continue;
            }

            TreeNode child = getChild(at);
            if (child == null || child.mesh == null || child.occupancy == OccupancyMask.EMPTY
                    || child.mesh.hasMissingColumns()) {
                return false;
            }
        }

        return true;
    }

    void attach(TreeNode child) {
        if (children == null) {
            children = new TreeNode[OccupancyMask.OCTANT_COUNT];
        }

        children[child.octant] = child;
        requestedOctants = OccupancyMask.set(requestedOctants, child.octant);
    }

    void detach(int at) {
        if (children != null) {
            children[at] = null;
        }

        requestedOctants = OccupancyMask.clear(requestedOctants, at);
    }

    long getLastSeen() {
        return lastSeen;
    }

    void seen(long walk) {
        lastSeen = walk;
    }

    boolean isBuilding() {
        return isBuilding;
    }

    boolean hasWholeMesh() {
        return mesh != null && !mesh.hasMissingColumns();
    }

    boolean isRevising() {
        return isBuilding && hasWholeMesh() && !isStale;
    }

    // Every hold on one cell returns the same handle, so the references are counted rather than listed.
    void hold(CellHandle handle) {
        if (pending == null) {
            pending = handle;
        }

        pendingReferenceCount++;
    }

    @Nullable CellHandle getPending() {
        return pending;
    }

    int getPendingReferenceCount() {
        return pendingReferenceCount;
    }

    void clearPending() {
        pending = null;
        pendingReferenceCount = 0;
    }

    long getRequest() {
        return request;
    }

    void startBuild(long dispatched, boolean isOutOfView, boolean isCounted) {
        request = dispatched;
        dispatchedAtNanos = System.nanoTime();
        isBuilding = true;
        isOutOfViewBuild = isOutOfView;
        isCountedBuild = isCounted;
    }

    long getDispatchedAtNanos() {
        return dispatchedAtNanos;
    }

    long getEmptySinceNanos() {
        return emptySinceNanos;
    }

    void inheritEmptySince(TreeNode from) {
        emptySinceNanos = from.emptySinceNanos;
    }

    void shownAt(long nowNanos) {
        for (TreeNode node = this; node != null && node.emptySinceNanos < nowNanos; node = node.parent) {
            node.emptySinceNanos = nowNanos;
        }
    }

    boolean isOutOfViewBuild() {
        return isOutOfViewBuild;
    }

    boolean isCountedBuild() {
        return isCountedBuild;
    }

    void meshed(MeshSummary built) {
        if (mesh == null && !isArriving()) {
            arrivedOctants |= built.occupancy();
        }

        mesh = built;
        if (!isOccupancyAhead) {
            occupancy = built.occupancy();
        }

        arrivedOctants &= occupancy;
        isOccupancyAhead = false;
        failureCount = 0;
        isBuilding = false;
        isOutOfViewBuild = false;
        isStale = false;
        if (parent != null) {
            parent.arrivedOctants = OccupancyMask.set(parent.arrivedOctants, octant);
        }
    }

    void refused() {
        mesh = null;
    }

    int buildFailed() {
        isBuilding = false;
        isStale = false;
        return ++failureCount;
    }

    void clearFailures() {
        failureCount = 0;
    }

    void markRebuild() {
        isRebuildMarked = true;
    }

    boolean tryTakeRebuild() {
        boolean isDue = isRebuildMarked;
        isRebuildMarked = false;
        return isDue;
    }

    boolean hasGivenWay() {
        return hasGivenWay;
    }

    void gaveWay(boolean hasGiven) {
        hasGivenWay = hasGiven;
    }

    boolean isStale() {
        return isStale;
    }

    void markStale() {
        isStale = true;
    }
}
