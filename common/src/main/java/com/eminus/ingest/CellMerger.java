package com.eminus.ingest;

import java.util.concurrent.atomic.AtomicLong;

import com.eminus.cell.Cell;
import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.EdgeMask;
import com.eminus.cell.FaceMask;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.cache.CellAccess;
import com.eminus.cell.cache.CellHandle;

public final class CellMerger {
    private static final long UNCHANGED = -1L;
    private static final int OCCUPANCY = 0;
    private static final int SEQUENCE = 1;
    private static final int WRITTEN_FIELD_COUNT = 2;
    private static final AtomicLong SEQUENCES = new AtomicLong();

    private final CellAccess cells;
    private final CellFrame frame;
    private final int lowestStoredLevel;
    private final CellChangeListener listener;

    public CellMerger(CellAccess cells, CellFrame frame, int lowestStoredLevel, CellChangeListener listener) {
        this.cells = cells;
        this.frame = frame;
        this.lowestStoredLevel = lowestStoredLevel;
        this.listener = listener;
    }

    public void merge(SectionPyramid pyramid, int sectionX, int sectionY, int sectionZ) {
        merge(pyramid, sectionX, sectionY, sectionZ, true);
    }

    public void mergeEveryLevel(SectionPyramid pyramid, int sectionX, int sectionY, int sectionZ) {
        merge(pyramid, sectionX, sectionY, sectionZ, false);
    }

    private void merge(SectionPyramid pyramid, int sectionX, int sectionY, int sectionZ,
            boolean shouldStopWhenUnchanged) {
        int blockX = sectionX * SectionPyramid.SECTION_SIDE_BLOCKS;
        int blockY = sectionY * SectionPyramid.SECTION_SIDE_BLOCKS;
        int blockZ = sectionZ * SectionPyramid.SECTION_SIDE_BLOCKS;

        for (int level = lowestStoredLevel; level <= DetailLevel.MAX; level++) {
            if (!tryMergeLevel(pyramid, level, blockX, blockY, blockZ) && shouldStopWhenUnchanged) {
                return;
            }
        }
    }

    public boolean isStoringBeyondOpenSky(int sectionX, int sectionY, int sectionZ) {
        int blockX = sectionX * SectionPyramid.SECTION_SIDE_BLOCKS;
        int blockY = sectionY * SectionPyramid.SECTION_SIDE_BLOCKS;
        int blockZ = sectionZ * SectionPyramid.SECTION_SIDE_BLOCKS;
        int sideVoxels = SectionPyramid.sideOf(lowestStoredLevel);
        int originX = CellFrame.voxelX(blockX, lowestStoredLevel);
        int originY = frame.voxelY(blockY, lowestStoredLevel);
        int originZ = CellFrame.voxelZ(blockZ, lowestStoredLevel);
        CellHandle handle = cells.open(frame.keyAt(lowestStoredLevel, blockX, blockY, blockZ));

        try {
            return handle.withCell(cell -> isHoldingBeyondOpenSky(cell, sideVoxels, originX, originY, originZ));
        } finally {
            cells.release(handle);
        }
    }

    private static boolean isHoldingBeyondOpenSky(Cell cell, int sideVoxels, int originX, int originY, int originZ) {
        for (int y = 0; y < sideVoxels; y++) {
            for (int z = 0; z < sideVoxels; z++) {
                for (int x = 0; x < sideVoxels; x++) {
                    if (!VoxelEntry.isOpenSky(cell.get(originX + x, originY + y, originZ + z))) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private boolean tryMergeLevel(SectionPyramid pyramid, int level, int blockX, int blockY, int blockZ) {
        CellHandle handle = cells.open(frame.keyAt(level, blockX, blockY, blockZ));
        long[] source = pyramid.getLevel(level);
        int sideVoxels = SectionPyramid.sideOf(level);
        int originX = CellFrame.voxelX(blockX, level);
        int originY = frame.voxelY(blockY, level);
        int originZ = CellFrame.voxelZ(blockZ, level);

        long[] written = new long[WRITTEN_FIELD_COUNT];
        long reach;
        try {
            reach = handle.withCell(cell -> {
                long levelReach = writeLevel(cell, source, sideVoxels, originX, originY, originZ);
                written[OCCUPANCY] = cell.getOccupancy();
                written[SEQUENCE] = SEQUENCES.incrementAndGet();
                return levelReach;
            });
        } catch (RuntimeException failure) {
            cells.release(handle);
            throw failure;
        }

        if (reach == UNCHANGED) {
            cells.release(handle);
            return false;
        }

        handle.markDirty();
        listener.changed(handle, (int) reach, (int) (reach >>> Integer.SIZE), (int) written[OCCUPANCY],
                written[SEQUENCE]);
        return true;
    }

    private static long writeLevel(Cell cell, long[] source, int sideVoxels, int originX, int originY, int originZ) {
        int faceMask = FaceMask.NONE;
        int edgeMask = EdgeMask.NONE;
        boolean isChanged = false;

        for (int y = 0; y < sideVoxels; y++) {
            for (int z = 0; z < sideVoxels; z++) {
                for (int x = 0; x < sideVoxels; x++) {
                    int voxelX = originX + x;
                    int voxelY = originY + y;
                    int voxelZ = originZ + z;
                    long entry = source[SectionPyramid.indexAt(sideVoxels, x, y, z)];
                    if (VoxelEntry.biome(entry) == VoxelEntry.KEPT_BIOME) {
                        entry = VoxelEntry.withBiome(entry, VoxelEntry.biome(cell.get(voxelX, voxelY, voxelZ)));
                    }

                    if (cell.trySet(voxelX, voxelY, voxelZ, entry)) {
                        isChanged = true;
                        int voxelFaces = FaceMask.of(voxelX, voxelY, voxelZ);
                        faceMask |= voxelFaces;
                        edgeMask |= EdgeMask.of(voxelFaces);
                    }
                }
            }
        }

        return isChanged ? (long) edgeMask << Integer.SIZE | faceMask : UNCHANGED;
    }
}
