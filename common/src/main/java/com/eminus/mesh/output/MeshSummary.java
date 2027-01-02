package com.eminus.mesh.output;

import com.eminus.cell.OccupancyMask;

public record MeshSummary(long key, int occupancy, int quadCount, int translucentQuadCount, boolean hasMissingColumns,
        long grandchildren, boolean isReadingBelow) {
    public MeshSummary(long key, int occupancy, int quadCount, int translucentQuadCount, boolean hasMissingColumns) {
        this(key, occupancy, quadCount, translucentQuadCount, hasMissingColumns, OccupancyMask.NO_GRANDCHILDREN, false);
    }

    public boolean isEmpty() {
        return quadCount == 0;
    }
}
