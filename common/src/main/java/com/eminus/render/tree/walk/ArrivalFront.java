package com.eminus.render.tree.walk;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.handoff.NearField;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.output.FrontState;
import com.eminus.render.tree.view.NearFieldCells;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import org.jspecify.annotations.Nullable;

final class ArrivalFront {
    private static final double NO_FRONT = Double.MAX_VALUE;
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private LongOpenHashSet shown = new LongOpenHashSet();
    private LongOpenHashSet shownAncestors = new LongOpenHashSet();
    private LongOpenHashSet nextShown = new LongOpenHashSet();
    private LongOpenHashSet nextAncestors = new LongOpenHashSet();
    private NearField nearField = NearField.NONE;
    private @Nullable CellFrame cellFrame;
    private double frontBlocks = NO_FRONT;
    private double outsideFrontBlocks = NO_FRONT;
    private double hiddenBlocks = NO_FRONT;
    private double outsideHiddenBlocks = NO_FRONT;
    private double eyeX;
    private double eyeZ;
    private double nearLimitBlocks;
    private int waitingNearCount;
    private int arrivingNearCount;
    private long holderKey;
    private @Nullable TreeNode holder;

    void begin(double x, double z, double nearBlocks, NearField field, CellFrame frame) {
        eyeX = x;
        eyeZ = z;
        nearLimitBlocks = nearBlocks;
        nearField = field;
        cellFrame = frame;
        frontBlocks = NO_FRONT;
        outsideFrontBlocks = NO_FRONT;
        hiddenBlocks = NO_FRONT;
        outsideHiddenBlocks = NO_FRONT;
        waitingNearCount = 0;
        arrivingNearCount = 0;
        holder = null;
    }

    int getWaitingNearCount() {
        return waitingNearCount;
    }

    int getArrivingNearCount() {
        return arrivingNearCount;
    }

    @Nullable TreeNode getHolder() {
        return holder;
    }

    void waiting(long key, @Nullable TreeNode node, boolean isArriving) {
        double distanceBlocks = horizontalDistanceBlocks(key);
        if (distanceBlocks < frontBlocks && !isDrawnByGame(key)) {
            frontBlocks = distanceBlocks;
            holderKey = key;
            holder = node;
        }

        if (distanceBlocks >= nearLimitBlocks) {
            return;
        }

        if (isArriving) {
            arrivingNearCount++;
        } else {
            waitingNearCount++;
        }
    }

    void waitingOutside(long key) {
        double distanceBlocks = horizontalDistanceBlocks(key);
        if (distanceBlocks < outsideFrontBlocks && !isDrawnByGame(key)) {
            outsideFrontBlocks = distanceBlocks;
        }
    }

    void hidden(long key, boolean isInView) {
        double distanceBlocks = horizontalDistanceBlocks(key);
        double nearestBlocks = isInView ? hiddenBlocks : outsideHiddenBlocks;
        if (distanceBlocks >= nearestBlocks || isDrawnByGame(key)) {
            return;
        }

        if (isInView) {
            hiddenBlocks = distanceBlocks;
        } else {
            outsideHiddenBlocks = distanceBlocks;
        }
    }

    private boolean isDrawnByGame(long key) {
        return cellFrame != null && NearFieldCells.isDrawing(nearField, cellFrame, key);
    }

    FrontState state(CellFrame frame, int hiddenBehind, int hiddenUnder, int hiddenUnderOutOfView, long now) {
        if (frontBlocks == NO_FRONT) {
            return FrontState.none(hiddenBehind, hiddenUnder, hiddenUnderOutOfView);
        }

        String place = holder == null ? FrontState.UNREQUESTED
                : holder.isBuilding() ? FrontState.BUILDING : FrontState.FAILED;
        long buildMillis = holder != null && holder.isBuilding() ? (now - holder.getDispatchedAtNanos()) / NANOS_PER_MILLI : 0L;
        return new FrontState((int) frontBlocks, CellKey.level(holderKey), CellFrame.originXOf(holderKey),
                frame.originYOf(holderKey), CellFrame.originZOf(holderKey), place, buildMillis, hiddenBehind,
                hiddenUnder, hiddenUnderOutOfView);
    }

    boolean isHeldBack(long key, boolean isInView) {
        double nearestBlocks = isInView ? Math.min(frontBlocks, hiddenBlocks)
                : Math.min(outsideFrontBlocks, outsideHiddenBlocks);
        return nearestBlocks != NO_FRONT && horizontalDistanceBlocks(key) > nearestBlocks && !isShownNear(key);
    }

    boolean isShownLastWalk(long key) {
        return shown.contains(key);
    }

    void shown(long key) {
        nextShown.add(key);
        long ancestor = key;
        for (int level = CellKey.level(key); level < DetailLevel.MAX; level++) {
            ancestor = CellKey.parent(ancestor);
            if (!nextAncestors.add(ancestor)) {
                return;
            }
        }
    }

    void finish() {
        LongOpenHashSet keys = shown;
        LongOpenHashSet ancestors = shownAncestors;
        shown = nextShown;
        shownAncestors = nextAncestors;
        nextShown = keys;
        nextAncestors = ancestors;
        nextShown.clear();
        nextAncestors.clear();
    }

    boolean isShownNear(long key) {
        if (shown.contains(key) || shownAncestors.contains(key)) {
            return true;
        }

        long ancestor = key;
        for (int level = CellKey.level(key); level < DetailLevel.MAX; level++) {
            ancestor = CellKey.parent(ancestor);
            if (shown.contains(ancestor)) {
                return true;
            }
        }

        return false;
    }

    private double horizontalDistanceBlocks(long key) {
        int sideBlocks = DetailLevel.blocksPerCell(CellKey.level(key));
        double dx = axisDistanceBlocks(CellFrame.originXOf(key), sideBlocks, eyeX);
        double dz = axisDistanceBlocks(CellFrame.originZOf(key), sideBlocks, eyeZ);
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double axisDistanceBlocks(int origin, int sideBlocks, double eye) {
        return Math.max(origin - eye, Math.max(0.0, eye - (origin + sideBlocks)));
    }
}
