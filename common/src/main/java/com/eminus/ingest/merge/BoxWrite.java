package com.eminus.ingest.merge;

import com.eminus.cell.Cell;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.EdgeMask;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.BuriedVoxels;
import com.eminus.cell.state.StateOpacity;
import com.eminus.ingest.pyramid.SectionPyramid;

final class BoxWrite {
    private static final int APRON_VOXELS = 2;
    private static final int MAX_BOX_VOXELS = SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final int MAX_WINDOW_SIDE = MAX_BOX_VOXELS + 2 * APRON_VOXELS;
    private static final int MAX_WINDOW_VOXELS = MAX_WINDOW_SIDE * MAX_WINDOW_SIDE * MAX_WINDOW_SIDE;
    private static final int LOW_STEP = -1;
    private static final int HIGH_STEP = 1;

    private final long[] entries = new long[MAX_BOX_VOXELS * MAX_BOX_VOXELS * MAX_BOX_VOXELS];
    private final boolean[] wholeBefore = new boolean[MAX_WINDOW_VOXELS];
    private final boolean[] wholeAfter = new boolean[MAX_WINDOW_VOXELS];
    private final boolean[] buriedBefore = new boolean[MAX_WINDOW_VOXELS];
    private final boolean[] buriedAfter = new boolean[MAX_WINDOW_VOXELS];
    private final boolean[] alongX = new boolean[MAX_WINDOW_VOXELS];
    private final boolean[] alongY = new boolean[MAX_WINDOW_VOXELS];

    private int side;
    private int window;
    private int originX;
    private int originY;
    private int originZ;

    private boolean isChanged;
    private boolean isRingWritten;
    private boolean hasBuriedVoxel;
    private int faceMask;
    private int edgeMask;
    private int requeuedSections;

    void startMerge() {
        requeuedSections = NeighborSections.NONE;
    }

    void write(Cell cell, long[] source, int sideVoxels, int boxX, int boxY, int boxZ, BuriedVoxels buried,
            int level) {
        side = sideVoxels;
        window = sideVoxels + 2 * APRON_VOXELS;
        originX = boxX;
        originY = boxY;
        originZ = boxZ;
        isChanged = false;
        isRingWritten = false;
        hasBuriedVoxel = false;
        faceMask = FaceMask.NONE;
        edgeMask = EdgeMask.NONE;

        StateOpacity opacity = buried.getOpacity(level);
        readSource(cell, source);
        readWhole(cell, buried, opacity);
        erode(wholeAfter, buriedAfter);
        erode(wholeBefore, buriedBefore);
        writeBox(cell, buried);
        reviewRing(cell, buried);
    }

    private void readSource(Cell cell, long[] source) {
        for (int y = 0; y < side; y++) {
            for (int z = 0; z < side; z++) {
                for (int x = 0; x < side; x++) {
                    long entry = source[SectionPyramid.indexAt(side, x, y, z)];
                    if (VoxelEntry.biome(entry) == VoxelEntry.KEPT_BIOME) {
                        entry = VoxelEntry.withBiome(entry,
                                VoxelEntry.biome(cell.get(originX + x, originY + y, originZ + z)));
                    }

                    entries[SectionPyramid.indexAt(side, x, y, z)] = entry;
                }
            }
        }
    }

    private void readWhole(Cell cell, BuriedVoxels buried, StateOpacity opacity) {
        for (int y = 0; y < window; y++) {
            for (int z = 0; z < window; z++) {
                for (int x = 0; x < window; x++) {
                    int at = windowIndex(x, y, z);
                    int cellX = originX + x - APRON_VOXELS;
                    int cellY = originY + y - APRON_VOXELS;
                    int cellZ = originZ + z - APRON_VOXELS;
                    if (!isInCell(cellX, cellY, cellZ)) {
                        wholeBefore[at] = false;
                        wholeAfter[at] = false;
                        continue;
                    }

                    boolean isWholeNow = buried.isWhole(cell.get(cellX, cellY, cellZ), opacity);
                    wholeBefore[at] = isWholeNow;
                    wholeAfter[at] = isInBox(x, y, z)
                            ? buried.isWhole(entries[boxIndex(x, y, z)], opacity)
                            : isWholeNow;
                }
            }
        }
    }

    private void erode(boolean[] whole, boolean[] eroded) {
        int rowStride = window;
        int layerStride = window * window;
        for (int y = 0; y < window; y++) {
            for (int z = 0; z < window; z++) {
                for (int x = 0; x < window; x++) {
                    int at = windowIndex(x, y, z);
                    alongX[at] = isInsideWindow(x) && whole[at - 1] && whole[at] && whole[at + 1];
                }
            }
        }

        for (int y = 0; y < window; y++) {
            for (int z = 0; z < window; z++) {
                for (int x = 0; x < window; x++) {
                    int at = windowIndex(x, y, z);
                    alongY[at] = isInsideWindow(y) && alongX[at - layerStride] && alongX[at] && alongX[at + layerStride];
                }
            }
        }

        for (int y = 0; y < window; y++) {
            for (int z = 0; z < window; z++) {
                for (int x = 0; x < window; x++) {
                    int at = windowIndex(x, y, z);
                    eroded[at] = isInsideWindow(z) && alongY[at - rowStride] && alongY[at] && alongY[at + rowStride];
                }
            }
        }
    }

    private void writeBox(Cell cell, BuriedVoxels buried) {
        for (int y = 0; y < side; y++) {
            for (int z = 0; z < side; z++) {
                for (int x = 0; x < side; x++) {
                    writeBoxVoxel(cell, buried, x, y, z);
                }
            }
        }
    }

    private void writeBoxVoxel(Cell cell, BuriedVoxels buried, int x, int y, int z) {
        int at = windowIndex(x + APRON_VOXELS, y + APRON_VOXELS, z + APRON_VOXELS);
        int cellX = originX + x;
        int cellY = originY + y;
        int cellZ = originZ + z;
        long entry = entries[SectionPyramid.indexAt(side, x, y, z)];
        if (buriedAfter[at] && BuriedVoxels.isInner(cellX, cellY, cellZ)) {
            entry = buried.bury(entry);
            hasBuriedVoxel = true;
        }

        if (cell.trySet(cellX, cellY, cellZ, entry)) {
            isChanged = true;
            int voxelFaces = FaceMask.of(cellX, cellY, cellZ);
            faceMask |= voxelFaces;
            edgeMask |= EdgeMask.of(voxelFaces);
        }
    }

    private void reviewRing(Cell cell, BuriedVoxels buried) {
        int from = APRON_VOXELS - 1;
        int to = APRON_VOXELS + side;
        for (int y = from; y <= to; y++) {
            for (int z = from; z <= to; z++) {
                for (int x = from; x <= to; x++) {
                    reviewRingVoxel(cell, buried, x, y, z);
                }
            }
        }
    }

    private void reviewRingVoxel(Cell cell, BuriedVoxels buried, int x, int y, int z) {
        int cellX = originX + x - APRON_VOXELS;
        int cellY = originY + y - APRON_VOXELS;
        int cellZ = originZ + z - APRON_VOXELS;
        if (isInBox(x, y, z) || !BuriedVoxels.isInner(cellX, cellY, cellZ)) {
            return;
        }

        int at = windowIndex(x, y, z);
        long current = cell.get(cellX, cellY, cellZ);
        if (buriedAfter[at]) {
            if (!buried.isReplacement(current) && cell.trySet(cellX, cellY, cellZ, buried.bury(current))) {
                isRingWritten = true;
            }

            return;
        }

        if (buriedBefore[at] && buried.isReplacement(current)) {
            requeuedSections |= NeighborSections.bitOf(stepOf(x), stepOf(y), stepOf(z));
        }
    }

    private int stepOf(int windowVoxel) {
        return windowVoxel < APRON_VOXELS ? LOW_STEP : windowVoxel >= APRON_VOXELS + side ? HIGH_STEP : 0;
    }

    private boolean isInBox(int x, int y, int z) {
        return isInBox(x) && isInBox(y) && isInBox(z);
    }

    private boolean isInBox(int windowVoxel) {
        return windowVoxel >= APRON_VOXELS && windowVoxel < APRON_VOXELS + side;
    }

    private boolean isInsideWindow(int windowVoxel) {
        return windowVoxel > 0 && windowVoxel < window - 1;
    }

    private static boolean isInCell(int x, int y, int z) {
        return isInCell(x) && isInCell(y) && isInCell(z);
    }

    private static boolean isInCell(int voxel) {
        return voxel >= 0 && voxel < DetailLevel.VOXELS_PER_SIDE;
    }

    private int boxIndex(int x, int y, int z) {
        return SectionPyramid.indexAt(side, x - APRON_VOXELS, y - APRON_VOXELS, z - APRON_VOXELS);
    }

    private int windowIndex(int x, int y, int z) {
        return (y * window + z) * window + x;
    }

    boolean isChanged() {
        return isChanged;
    }

    boolean isRingWritten() {
        return isRingWritten;
    }

    boolean hasBuriedVoxel() {
        return hasBuriedVoxel;
    }

    int getFaceMask() {
        return faceMask;
    }

    int getEdgeMask() {
        return edgeMask;
    }

    int getRequeuedSections() {
        return requeuedSections;
    }
}
