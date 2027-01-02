package com.eminus.render.tree.node;

import com.eminus.cell.CellKey;
import com.eminus.cell.OccupancyMask;
import com.eminus.cell.cache.CellHandle;
import com.eminus.mesh.output.MeshSummary;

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

    @Nullable public TreeNode getParent() {
        return parent;
    }

    int getOctant() {
        return octant;
    }

    public int getOccupancy() {
        return mesh == null ? OccupancyMask.EMPTY : occupancy;
    }

    public boolean tryChangeOccupancy(int occupied, long sequence) {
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

    public void shown() {
        if (mesh != null) {
            arrivedOctants |= mesh.occupancy() & occupancy;
        }
    }

    public boolean hasArrivingOctants() {
        return (getOccupancy() & ~arrivedOctants) != OccupancyMask.EMPTY;
    }

    public boolean isOctantArriving(int at) {
        return OccupancyMask.isSet(getOccupancy() & ~arrivedOctants, at);
    }

    public boolean isArriving() {
        if (parent == null) {
            return false;
        }

        return parent.mesh == null ? parent.isArriving() : parent.isOctantArriving(octant);
    }

    public int grandchildren(int octant) {
        return mesh == null ? OccupancyMask.EMPTY : OccupancyMask.grandchildren(mesh.grandchildren(), octant);
    }

    @Nullable public TreeNode getChild(int at) {
        return children == null ? null : children[at];
    }

    public int getRequestedOctants() {
        return requestedOctants;
    }

    public int missingOctants() {
        return getOccupancy() & ~requestedOctants;
    }

    public boolean areChildrenReady() {
        return areMeshedIn(readyOctants());
    }

    public boolean isChildStuck() {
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

    public void markDescended() {
        int occupied = getOccupancy();
        if (areMeshedIn(occupied)) {
            descendedOccupancy = occupied;
        }
    }

    public boolean areChildrenMeshed() {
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

    public void detach(int at) {
        if (children != null) {
            children[at] = null;
        }

        requestedOctants = OccupancyMask.clear(requestedOctants, at);
    }

    public long getLastSeen() {
        return lastSeen;
    }

    public void seen(long walk) {
        lastSeen = walk;
    }

    public boolean isBuilding() {
        return isBuilding;
    }

    public boolean hasWholeMesh() {
        return mesh != null && !mesh.hasMissingColumns();
    }

    public boolean isRevising() {
        return isBuilding && hasWholeMesh() && !isStale;
    }

    // Every hold on one cell returns the same handle, so the references are counted rather than listed.
    public void hold(CellHandle handle) {
        if (pending == null) {
            pending = handle;
        }

        pendingReferenceCount++;
    }

    @Nullable public CellHandle getPending() {
        return pending;
    }

    public int getPendingReferenceCount() {
        return pendingReferenceCount;
    }

    public void clearPending() {
        pending = null;
        pendingReferenceCount = 0;
    }

    public long getRequest() {
        return request;
    }

    public void startBuild(long dispatched, boolean isOutOfView, boolean isCounted) {
        request = dispatched;
        dispatchedAtNanos = System.nanoTime();
        isBuilding = true;
        isOutOfViewBuild = isOutOfView;
        isCountedBuild = isCounted;
    }

    public long getDispatchedAtNanos() {
        return dispatchedAtNanos;
    }

    public long getEmptySinceNanos() {
        return emptySinceNanos;
    }

    public void inheritEmptySince(TreeNode from) {
        emptySinceNanos = from.emptySinceNanos;
    }

    public void shownAt(long nowNanos) {
        for (TreeNode node = this; node != null && node.emptySinceNanos < nowNanos; node = node.parent) {
            node.emptySinceNanos = nowNanos;
        }
    }

    public boolean isOutOfViewBuild() {
        return isOutOfViewBuild;
    }

    public boolean isCountedBuild() {
        return isCountedBuild;
    }

    public void meshed(MeshSummary built) {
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

    public void refused() {
        mesh = null;
    }

    public int buildFailed() {
        isBuilding = false;
        isStale = false;
        return ++failureCount;
    }

    public void clearFailures() {
        failureCount = 0;
    }

    public void markRebuild() {
        isRebuildMarked = true;
    }

    public boolean tryTakeRebuild() {
        boolean isDue = isRebuildMarked;
        isRebuildMarked = false;
        return isDue;
    }

    public boolean hasGivenWay() {
        return hasGivenWay;
    }

    public void gaveWay(boolean hasGiven) {
        hasGivenWay = hasGiven;
    }

    public boolean isStale() {
        return isStale;
    }

    public void markStale() {
        isStale = true;
    }
}
