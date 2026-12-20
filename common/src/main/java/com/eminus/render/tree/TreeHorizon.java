package com.eminus.render.tree;

import com.eminus.cell.DetailLevel;
import com.eminus.settings.FarDistance;

final class TreeHorizon {
    static final double RING_RATIO = 1.5;
    static final double LIFT_RATIO = 1.1;
    static final int LIFT_FRAMES = 300;
    static final double UNBOUNDED = Double.POSITIVE_INFINITY;

    private static final double UNLOCK_BLOCKS_SQUARED = (double) TreeRoots.MOVE_BLOCKS * TreeRoots.MOVE_BLOCKS;
    private static final double[] RING_DIVISORS = ringDivisors();

    private double horizon = UNBOUNDED;
    private boolean isLifted;
    private boolean isLocked;
    private double lockX;
    private double lockZ;
    private int quietFrames;

    static double key(double horizontalDistanceBlocks, int parentLevel) {
        return horizontalDistanceBlocks / RING_DIVISORS[parentLevel - 1 - DetailLevel.MIN];
    }

    boolean canRefine(double key) {
        return key < horizon;
    }

    void lower(double key) {
        horizon = Math.min(horizon, key);
        quietFrames = 0;
    }

    void reset() {
        horizon = UNBOUNDED;
        isLifted = false;
        isLocked = false;
        quietFrames = 0;
    }

    boolean tryLift(CameraFrame camera, boolean isIdle) {
        if (isLocked && hasMoved(camera)) {
            isLocked = false;
        }

        if (camera.isUnderPressure()) {
            quietFrames = 0;
            if (isLifted) {
                isLifted = false;
                isLocked = true;
                lockX = camera.eyeX();
                lockZ = camera.eyeZ();
            }

            return false;
        }

        if (isSettled() || !isIdle) {
            quietFrames = 0;
            return false;
        }

        if (++quietFrames < LIFT_FRAMES) {
            return false;
        }

        quietFrames = 0;
        isLifted = true;
        horizon *= LIFT_RATIO;
        if (horizon >= (double) camera.farCells() * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL) {
            horizon = UNBOUNDED;
        }

        return true;
    }

    boolean isSettled() {
        return !isBounded() || isLocked;
    }

    boolean isBounded() {
        return horizon != UNBOUNDED;
    }

    double getHorizon() {
        return horizon;
    }

    boolean isLocked() {
        return isLocked;
    }

    private boolean hasMoved(CameraFrame camera) {
        double dx = camera.eyeX() - lockX;
        double dz = camera.eyeZ() - lockZ;
        return dx * dx + dz * dz >= UNLOCK_BLOCKS_SQUARED;
    }

    private static double[] ringDivisors() {
        double[] divisors = new double[DetailLevel.COUNT];
        for (int level = 0; level < divisors.length; level++) {
            divisors[level] = Math.pow(RING_RATIO, level);
        }

        return divisors;
    }
}
