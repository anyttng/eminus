package com.eminus.render.tree.view;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;

import org.joml.FrustumIntersection;
import org.joml.Vector3fc;

public final class CellBox {
    private static final double HALF = 0.5;

    private int level;
    private double minX;
    private double minY;
    private double minZ;
    private double maxX;
    private double maxY;
    private double maxZ;

    public CellBox set(CellFrame frame, long key, CameraFrame camera) {
        level = CellKey.level(key);
        int sideBlocks = DetailLevel.blocksPerCell(level);

        minX = CellFrame.originXOf(key) - camera.eyeX();
        minY = frame.originYOf(key) - camera.eyeY();
        minZ = CellFrame.originZOf(key) - camera.eyeZ();
        maxX = minX + sideBlocks;
        maxY = minY + sideBlocks;
        maxZ = minZ + sideBlocks;
        return this;
    }

    int getLevel() {
        return level;
    }

    double distanceBlocks() {
        return Math.sqrt(axisDistanceSquared(minX, maxX) + axisDistanceSquared(minY, maxY)
                + axisDistanceSquared(minZ, maxZ));
    }

    public double horizontalDistanceBlocks() {
        return Math.sqrt(axisDistanceSquared(minX, maxX) + axisDistanceSquared(minZ, maxZ));
    }

    public double angleRadians(Vector3fc axis) {
        double x = (minX + maxX) * HALF;
        double y = (minY + maxY) * HALF;
        double z = (minZ + maxZ) * HALF;
        double lengthBlocks = Math.sqrt(x * x + y * y + z * z);
        if (lengthBlocks == 0.0) {
            return 0.0;
        }

        double cosine = (x * axis.x() + y * axis.y() + z * axis.z()) / lengthBlocks;
        return Math.acos(Math.clamp(cosine, -1.0, 1.0));
    }

    public boolean isInFrustum(FrustumIntersection frustum) {
        return frustum.testAab((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
    }

    private static double axisDistanceSquared(double min, double max) {
        double outside = Math.max(min, Math.max(0.0, -max));
        return outside * outside;
    }
}
