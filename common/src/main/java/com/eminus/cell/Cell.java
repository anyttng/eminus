package com.eminus.cell;

import java.util.Arrays;

import org.jspecify.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

public final class Cell {
    private static final int VOXELS = DetailLevel.VOXELS_PER_CELL;
    public static final int MAX_PALETTE = 0x1_0000;

    private static final int INDEX_MASK = MAX_PALETTE - 1;
    private static final int ABSENT = -1;
    private static final int INITIAL_PALETTE_CAPACITY = 16;

    private final long key;
    private final short[] indices;
    private final int[] octantCounts = new int[OccupancyMask.OCTANT_COUNT];

    private long[] palette;
    private int paletteEntryCount;
    private int occupancy = OccupancyMask.EMPTY;
    private @Nullable Long2IntMap paletteLookup;

    public static Cell blank(long key) {
        long[] palette = new long[INITIAL_PALETTE_CAPACITY];
        palette[0] = VoxelEntry.AIR;
        return new Cell(key, palette, 1, new short[VOXELS]);
    }

    public static Cell of(long key, long[] palette, short[] indices) {
        Cell cell = new Cell(key, palette, palette.length, indices);
        cell.recountOctants();
        return cell;
    }

    private Cell(long key, long[] palette, int paletteEntryCount, short[] indices) {
        this.key = key;
        this.palette = palette;
        this.paletteEntryCount = paletteEntryCount;
        this.indices = indices;
    }

    public long getKey() {
        return key;
    }

    public int getOccupancy() {
        return occupancy;
    }

    public boolean isEmpty() {
        return OccupancyMask.isEmpty(occupancy);
    }

    public long grandchildOccupancy() {
        long mask = OccupancyMask.NO_GRANDCHILDREN;
        if (isEmpty()) {
            return mask;
        }

        for (int voxel = 0; voxel < VOXELS; voxel++) {
            if (!VoxelEntry.isAir(palette[indices[voxel] & INDEX_MASK])) {
                mask |= 1L << OccupancyMask.grandchildOf(DetailLevel.voxelX(voxel), DetailLevel.voxelY(voxel),
                        DetailLevel.voxelZ(voxel));
            }
        }

        return mask;
    }

    public int getPaletteEntryCount() {
        return paletteEntryCount;
    }

    public long getPaletteEntry(int index) {
        return palette[index];
    }

    public long[] copyPalette() {
        return Arrays.copyOf(palette, paletteEntryCount);
    }

    public short[] getIndices() {
        return indices;
    }

    public long get(int x, int y, int z) {
        return palette[indices[DetailLevel.voxelIndex(x, y, z)] & INDEX_MASK];
    }

    public boolean trySet(int x, int y, int z, long entry) {
        int voxel = DetailLevel.voxelIndex(x, y, z);
        long previous = palette[indices[voxel] & INDEX_MASK];
        if (previous == entry) {
            return false;
        }

        indices[voxel] = (short) indexOf(entry);
        updateOctant(OccupancyMask.octantOf(x, y, z), previous, entry);
        return true;
    }

    public void expand(long[] scratch) {
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            scratch[voxel] = palette[indices[voxel] & INDEX_MASK];
        }
    }

    public boolean tryReadBack(long[] scratch) {
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            if (palette[indices[voxel] & INDEX_MASK] != scratch[voxel]) {
                rebuild(scratch);
                return true;
            }
        }

        return false;
    }

    private void rebuild(long[] scratch) {
        long[] rebuilt = new long[INITIAL_PALETTE_CAPACITY];
        Long2IntMap lookup = newLookup(INITIAL_PALETTE_CAPACITY);
        int entryCount = 0;

        for (int voxel = 0; voxel < VOXELS; voxel++) {
            long entry = scratch[voxel];
            int index = lookup.get(entry);
            if (index == ABSENT) {
                if (entryCount == rebuilt.length) {
                    rebuilt = Arrays.copyOf(rebuilt, Math.min(rebuilt.length * 2, VOXELS));
                }

                rebuilt[entryCount] = entry;
                lookup.put(entry, entryCount);
                index = entryCount++;
            }

            indices[voxel] = (short) index;
        }

        palette = rebuilt;
        paletteEntryCount = entryCount;
        paletteLookup = lookup;
        recountOctants();
    }

    private int indexOf(long entry) {
        int existing = lookup().get(entry);
        if (existing != ABSENT) {
            return existing;
        }

        if (paletteEntryCount == MAX_PALETTE) {
            compact();
        } else if (paletteEntryCount == palette.length) {
            palette = Arrays.copyOf(palette, Math.min(palette.length * 2, MAX_PALETTE));
        }

        palette[paletteEntryCount] = entry;
        lookup().put(entry, paletteEntryCount);
        return paletteEntryCount++;
    }

    private void compact() {
        long[] compacted = new long[palette.length];
        int[] remap = new int[paletteEntryCount];
        Arrays.fill(remap, ABSENT);
        int entryCount = 0;

        for (int voxel = 0; voxel < VOXELS; voxel++) {
            int index = indices[voxel] & INDEX_MASK;
            if (remap[index] == ABSENT) {
                compacted[entryCount] = palette[index];
                remap[index] = entryCount++;
            }

            indices[voxel] = (short) remap[index];
        }

        palette = compacted;
        paletteEntryCount = entryCount;
        paletteLookup = null;
    }

    private Long2IntMap lookup() {
        if (paletteLookup == null) {
            Long2IntMap lookup = newLookup(paletteEntryCount);
            for (int index = 0; index < paletteEntryCount; index++) {
                lookup.put(palette[index], index);
            }

            paletteLookup = lookup;
        }

        return paletteLookup;
    }

    private static Long2IntMap newLookup(int capacity) {
        Long2IntOpenHashMap lookup = new Long2IntOpenHashMap(capacity);
        lookup.defaultReturnValue(ABSENT);
        return lookup;
    }

    private void updateOctant(int octant, long previous, long entry) {
        int delta = (VoxelEntry.isAir(entry) ? 0 : 1) - (VoxelEntry.isAir(previous) ? 0 : 1);
        if (delta == 0) {
            return;
        }

        octantCounts[octant] += delta;
        occupancy = octantCounts[octant] == 0
                ? OccupancyMask.clear(occupancy, octant)
                : OccupancyMask.set(occupancy, octant);
    }

    private void recountOctants() {
        countOctants();
        occupancy = OccupancyMask.EMPTY;
        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            if (octantCounts[octant] > 0) {
                occupancy = OccupancyMask.set(occupancy, octant);
            }
        }
    }

    private void countOctants() {
        Arrays.fill(octantCounts, 0);
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            if (!VoxelEntry.isAir(palette[indices[voxel] & INDEX_MASK])) {
                octantCounts[octantOfVoxel(voxel)]++;
            }
        }
    }

    private static int octantOfVoxel(int voxel) {
        return OccupancyMask.octantOf(DetailLevel.voxelX(voxel), DetailLevel.voxelY(voxel), DetailLevel.voxelZ(voxel));
    }
}
