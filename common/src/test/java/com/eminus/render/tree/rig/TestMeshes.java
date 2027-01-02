package com.eminus.render.tree.rig;

import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;

public final class TestMeshes {
    private static final int ONE_QUAD = 1;

    public static CellMesh of(long key, int occupancy) {
        return of(key, occupancy, ONE_QUAD);
    }

    public static CellMesh of(long key, int occupancy, int quadCount) {
        int[] counts = new int[QuadGroups.COUNT];
        counts[0] = quadCount;
        return new CellMesh(key, occupancy, new long[quadCount], new int[QuadGroups.COUNT], counts, new long[0]);
    }

    public static CellMesh naming(long key, int occupancy, int modelId) {
        int[] counts = new int[QuadGroups.COUNT];
        counts[0] = ONE_QUAD;
        return new CellMesh(key, occupancy, new long[] {Quad.data(0, modelId, 0)}, new int[QuadGroups.COUNT], counts,
                new long[0]);
    }

    public static MeshSummary summary(long key, int occupancy) {
        return of(key, occupancy).summary();
    }

    public static MeshSummary summary(long key, int occupancy, long grandchildren) {
        return of(key, occupancy).withGrandchildren(grandchildren).summary();
    }

    private TestMeshes() {
    }
}
