package com.eminus.mesh.merge;

import java.util.Arrays;

import com.eminus.cell.DetailLevel;

public final class FacePlane {
    private static final int SIDE_VOXELS = DetailLevel.VOXELS_PER_SIDE;

    private final long[] data = new long[SIDE_VOXELS * SIDE_VOXELS];
    private final int[] occlusion = new int[SIDE_VOXELS * SIDE_VOXELS];
    private final int[] rows = new int[SIDE_VOXELS];

    private int count;

    public void clear() {
        Arrays.fill(rows, 0);
        count = 0;
    }

    public void set(int u, int v, long value, int word) {
        data[v * SIDE_VOXELS + u] = value;
        occlusion[v * SIDE_VOXELS + u] = word;
        rows[v] |= 1 << u;
        count++;
    }

    public long data(int u, int v) {
        return data[v * SIDE_VOXELS + u];
    }

    public int occlusion(int u, int v) {
        return occlusion[v * SIDE_VOXELS + u];
    }

    public int getRow(int v) {
        return rows[v];
    }

    public boolean isEmpty() {
        return count == 0;
    }
}
