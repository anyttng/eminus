package com.eminus.render.tree.node;

import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongComparator;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public final class TreeRoots {
    public static final int MOVE_BLOCKS = 128;
    public static final int COLUMNS_PER_UPDATE = 64;

    private static final int NO_RADIUS = -1;
    private static final long MOVE_BLOCKS_SQUARED = (long) MOVE_BLOCKS * MOVE_BLOCKS;
    private static final long LOW_MASK = 0xFFFF_FFFFL;

    public interface Columns {
        void added(int cellX, int cellZ);

        void removed(int cellX, int cellZ);
    }

    private final LongOpenHashSet present = new LongOpenHashSet();
    private final LongArrayList toAdd = new LongArrayList();
    private final LongArrayList toRemove = new LongArrayList();

    private double anchorX;
    private double anchorZ;
    private int radiusCells = NO_RADIUS;
    private int centerX;
    private int centerZ;

    public boolean tryUpdate(double eyeX, double eyeZ, int radiusCells, Columns columns) {
        if (this.radiusCells != radiusCells || hasMoved(eyeX, eyeZ)) {
            recenter(eyeX, eyeZ, radiusCells);
        }

        return tryDrain(columns);
    }

    public int getColumnCount() {
        return present.size();
    }

    public boolean isPending() {
        return !toAdd.isEmpty() || !toRemove.isEmpty();
    }

    static long column(int cellX, int cellZ) {
        return ((long) cellX << Integer.SIZE) | (cellZ & LOW_MASK);
    }

    static int cellX(long column) {
        return (int) (column >> Integer.SIZE);
    }

    static int cellZ(long column) {
        return (int) column;
    }

    private boolean hasMoved(double eyeX, double eyeZ) {
        double dx = eyeX - anchorX;
        double dz = eyeZ - anchorZ;
        return dx * dx + dz * dz >= MOVE_BLOCKS_SQUARED;
    }

    private void recenter(double eyeX, double eyeZ, int radiusCells) {
        anchorX = eyeX;
        anchorZ = eyeZ;
        this.radiusCells = radiusCells;
        centerX = CellFrame.cellX((int) Math.floor(eyeX), DetailLevel.MAX);
        centerZ = CellFrame.cellZ((int) Math.floor(eyeZ), DetailLevel.MAX);
        toAdd.clear();
        toRemove.clear();

        for (int cellX = centerX - radiusCells; cellX <= centerX + radiusCells; cellX++) {
            for (int cellZ = centerZ - radiusCells; cellZ <= centerZ + radiusCells; cellZ++) {
                long column = column(cellX, cellZ);
                if (isInDisc(cellX, cellZ) && !present.contains(column)) {
                    toAdd.add(column);
                }
            }
        }

        LongIterator kept = present.iterator();
        while (kept.hasNext()) {
            long column = kept.nextLong();
            if (!isInDisc(cellX(column), cellZ(column))) {
                toRemove.add(column);
            }
        }

        toAdd.sort((LongComparator) (left, right) -> Long.compare(distanceSquaredCells(right), distanceSquaredCells(left)));
    }

    private boolean isInDisc(int cellX, int cellZ) {
        int dx = cellX - centerX;
        int dz = cellZ - centerZ;
        return dx * dx + dz * dz <= radiusCells * radiusCells;
    }

    private long distanceSquaredCells(long column) {
        long dx = (long) cellX(column) - centerX;
        long dz = (long) cellZ(column) - centerZ;
        return dx * dx + dz * dz;
    }

    private boolean tryDrain(Columns columns) {
        int budget = COLUMNS_PER_UPDATE;
        boolean isChanged = false;

        while (budget > 0 && !toRemove.isEmpty()) {
            long column = toRemove.removeLong(toRemove.size() - 1);
            present.remove(column);
            columns.removed(cellX(column), cellZ(column));
            budget--;
            isChanged = true;
        }

        while (budget > 0 && !toAdd.isEmpty()) {
            long column = toAdd.removeLong(toAdd.size() - 1);
            present.add(column);
            columns.added(cellX(column), cellZ(column));
            budget--;
            isChanged = true;
        }

        return isChanged;
    }
}
