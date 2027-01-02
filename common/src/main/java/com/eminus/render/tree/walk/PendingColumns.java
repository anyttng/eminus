package com.eminus.render.tree.walk;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

final class PendingColumns {
    private static final int COLUMN_BLOCKS = DetailLevel.blocksPerCell(DetailLevel.MIN);
    private static final int NONE = Integer.MIN_VALUE;
    private static final int NO_TOP = Integer.MAX_VALUE;
    private static final long LOW_MASK = 0xFFFF_FFFFL;

    private final Long2IntOpenHashMap highestBottom = new Long2IntOpenHashMap();
    private final Long2IntOpenHashMap lowestTop = new Long2IntOpenHashMap();

    PendingColumns() {
        highestBottom.defaultReturnValue(NONE);
        lowestTop.defaultReturnValue(NO_TOP);
    }

    void clear() {
        highestBottom.clear();
        lowestTop.clear();
    }

    void waiting(CellFrame frame, long key) {
        int bottom = frame.originYOf(key);
        int sideBlocks = DetailLevel.blocksPerCell(CellKey.level(key));
        int top = bottom + sideBlocks;
        int firstX = Math.floorDiv(CellFrame.originXOf(key), COLUMN_BLOCKS);
        int firstZ = Math.floorDiv(CellFrame.originZOf(key), COLUMN_BLOCKS);
        int columnCount = sideBlocks / COLUMN_BLOCKS;

        for (int x = firstX; x < firstX + columnCount; x++) {
            for (int z = firstZ; z < firstZ + columnCount; z++) {
                long column = column(x, z);
                if (bottom > highestBottom.get(column)) {
                    highestBottom.put(column, bottom);
                }

                if (top < lowestTop.get(column)) {
                    lowestTop.put(column, top);
                }
            }
        }
    }

    boolean isOverWaiting(CellFrame frame, long key) {
        if (lowestTop.isEmpty()) {
            return false;
        }

        int bottom = frame.originYOf(key);
        int sideBlocks = DetailLevel.blocksPerCell(CellKey.level(key));
        int firstX = Math.floorDiv(CellFrame.originXOf(key), COLUMN_BLOCKS);
        int firstZ = Math.floorDiv(CellFrame.originZOf(key), COLUMN_BLOCKS);
        int columnCount = sideBlocks / COLUMN_BLOCKS;

        for (int x = firstX; x < firstX + columnCount; x++) {
            for (int z = firstZ; z < firstZ + columnCount; z++) {
                if (lowestTop.get(column(x, z)) <= bottom) {
                    return true;
                }
            }
        }

        return false;
    }

    boolean isUnderWaiting(CellFrame frame, long key) {
        if (highestBottom.isEmpty()) {
            return false;
        }

        int top = frame.originYOf(key) + DetailLevel.blocksPerCell(CellKey.level(key));
        int sideBlocks = DetailLevel.blocksPerCell(CellKey.level(key));
        int firstX = Math.floorDiv(CellFrame.originXOf(key), COLUMN_BLOCKS);
        int firstZ = Math.floorDiv(CellFrame.originZOf(key), COLUMN_BLOCKS);
        int columnCount = sideBlocks / COLUMN_BLOCKS;

        for (int x = firstX; x < firstX + columnCount; x++) {
            for (int z = firstZ; z < firstZ + columnCount; z++) {
                if (highestBottom.get(column(x, z)) >= top) {
                    return true;
                }
            }
        }

        return false;
    }

    private static long column(int x, int z) {
        return ((long) x << Integer.SIZE) | (z & LOW_MASK);
    }
}
