package com.eminus.mesh.voxel;

import java.util.Arrays;
import java.util.function.IntConsumer;

import com.eminus.cell.Cell;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

public final class CellVoxels {
    public static final int APRON_VOXELS = 2;

    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;
    private static final int PADDED_VOXELS = SIDE_VOXELS + 2 * APRON_VOXELS;
    private static final int BIOME_MARGIN_VOXELS = TintBlend.MAX_RADIUS_VOXELS;
    private static final int BIOME_WINDOW_VOXELS = SIDE_VOXELS + 2 * BIOME_MARGIN_VOXELS;

    private final long[] interior = new long[DetailLevel.VOXELS_PER_CELL];
    private final long[] padded = new long[PADDED_VOXELS * PADDED_VOXELS * PADDED_VOXELS];
    private final boolean[] covered = new boolean[ColumnCoverage.GRID_SIDE_VOXELS * ColumnCoverage.GRID_SIDE_VOXELS];
    private final int[] biomes = new int[BIOME_WINDOW_VOXELS * BIOME_WINDOW_VOXELS * SIDE_VOXELS];
    private final long[] below = new long[DetailLevel.VOXELS_PER_CELL];
    private final IntArrayList paletteStates = new IntArrayList();

    private boolean isBelowLoaded;

    public CellVoxels() {
        Arrays.fill(covered, true);
    }

    public void load(Cell cell) {
        cell.expand(interior);
        loadPaletteStates(cell);
        isBelowLoaded = false;
        Arrays.fill(biomes, VoxelEntry.UNKNOWN_BIOME);
        Arrays.fill(padded, VoxelEntry.AIR);

        for (int y = 0; y < SIDE_VOXELS; y++) {
            for (int z = 0; z < SIDE_VOXELS; z++) {
                System.arraycopy(interior, DetailLevel.voxelIndex(0, y, z), padded, index(0, y, z), SIDE_VOXELS);
                for (int x = 0; x < SIDE_VOXELS; x++) {
                    biomes[biomeIndex(x, y, z)] = VoxelEntry.biome(interior[DetailLevel.voxelIndex(x, y, z)]);
                }
            }
        }
    }

    public void loadBiomes(Cell neighbor, int cellX, int cellZ, int radiusVoxels) {
        int offsetX = cellX * SIDE_VOXELS;
        int offsetZ = cellZ * SIDE_VOXELS;
        int fromX = Math.max(-radiusVoxels, offsetX);
        int toX = Math.min(SIDE_VOXELS + radiusVoxels, offsetX + SIDE_VOXELS);
        int fromZ = Math.max(-radiusVoxels, offsetZ);
        int toZ = Math.min(SIDE_VOXELS + radiusVoxels, offsetZ + SIDE_VOXELS);

        for (int y = 0; y < SIDE_VOXELS; y++) {
            for (int z = fromZ; z < toZ; z++) {
                for (int x = fromX; x < toX; x++) {
                    biomes[biomeIndex(x, y, z)] = VoxelEntry.biome(neighbor.get(x - offsetX, y, z - offsetZ));
                }
            }
        }
    }

    public int getBiome(int x, int y, int z) {
        return biomes[biomeIndex(x, y, z)];
    }

    public void loadCoverage(ColumnCoverage coverage, long key) {
        coverage.fill(key, covered);
    }

    public boolean isCovered(int x, int z) {
        return covered[ColumnCoverage.index(x, z)];
    }

    public void loadRegion(int stepX, int stepY, int stepZ, Cell neighbor) {
        for (int y = from(stepY); y < to(stepY); y++) {
            for (int z = from(stepZ); z < to(stepZ); z++) {
                for (int x = from(stepX); x < to(stepX); x++) {
                    padded[index(x, y, z)] = neighbor.get(x - stepX * SIDE_VOXELS, y - stepY * SIDE_VOXELS, z - stepZ * SIDE_VOXELS);
                }
            }
        }
    }

    public boolean hasVoxelsNear(int stepX, int stepY, int stepZ) {
        for (int y = nearFrom(stepY); y < nearTo(stepY); y++) {
            for (int z = nearFrom(stepZ); z < nearTo(stepZ); z++) {
                for (int x = nearFrom(stepX); x < nearTo(stepX); x++) {
                    if (!VoxelEntry.isAir(padded[index(x, y, z)])) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    public void loadBelow(Cell neighbor) {
        neighbor.expand(below);
        isBelowLoaded = true;
    }

    public boolean isBelowLoaded() {
        return isBelowLoaded;
    }

    public long getBelow(int x, int y, int z) {
        return below[DetailLevel.voxelIndex(x, y, z)];
    }

    public long getEntry(int x, int y, int z) {
        return padded[index(x, y, z)];
    }

    public IntList getPaletteStates() {
        return paletteStates;
    }

    public void forEachFacingState(IntConsumer action) {
        for (int u = 0; u < SIDE_VOXELS; u++) {
            for (int v = 0; v < SIDE_VOXELS; v++) {
                acceptState(action, getEntry(-1, u, v));
                acceptState(action, getEntry(SIDE_VOXELS, u, v));
                acceptState(action, getEntry(u, -1, v));
                acceptState(action, getEntry(u, SIDE_VOXELS, v));
                acceptState(action, getEntry(u, v, -1));
                acceptState(action, getEntry(u, v, SIDE_VOXELS));
            }
        }
    }

    private void loadPaletteStates(Cell cell) {
        paletteStates.clear();
        for (int index = 0; index < cell.getPaletteEntryCount(); index++) {
            long entry = cell.getPaletteEntry(index);
            if (!VoxelEntry.isAir(entry)) {
                paletteStates.add(VoxelEntry.state(entry));
            }
        }
    }

    private static void acceptState(IntConsumer action, long entry) {
        if (!VoxelEntry.isAir(entry)) {
            action.accept(VoxelEntry.state(entry));
        }
    }

    private static int from(int step) {
        return step < 0 ? -APRON_VOXELS : step > 0 ? SIDE_VOXELS : 0;
    }

    private static int to(int step) {
        return step < 0 ? 0 : step > 0 ? SIDE_VOXELS + APRON_VOXELS : SIDE_VOXELS;
    }

    private static int nearFrom(int step) {
        return step > 0 ? SIDE_VOXELS - APRON_VOXELS : 0;
    }

    private static int nearTo(int step) {
        return step < 0 ? APRON_VOXELS : SIDE_VOXELS;
    }

    private static int index(int x, int y, int z) {
        return ((y + APRON_VOXELS) * PADDED_VOXELS + z + APRON_VOXELS) * PADDED_VOXELS + x + APRON_VOXELS;
    }

    private static int biomeIndex(int x, int y, int z) {
        return (y * BIOME_WINDOW_VOXELS + z + BIOME_MARGIN_VOXELS) * BIOME_WINDOW_VOXELS + x + BIOME_MARGIN_VOXELS;
    }
}
