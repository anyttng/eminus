package com.eminus.mesh.output;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.quad.Quad;
import com.eminus.mesh.quad.QuadGroups;

import org.junit.jupiter.api.Test;

class CellMeshTest {
    private static final long KEY = CellKey.pack(DetailLevel.MIN, 0, 0, 0);
    private static final int HIGHER_MODEL = 17;
    private static final int LOWER_MODEL = 3;
    private static final int NO_OCCLUSION = 0;
    private static final long GRANDCHILDREN = 0b1010L;

    @Test
    void aMeshNeedsEveryModelUpToTheHighestItsQuadsName() {
        MeshBuffer buffer = new MeshBuffer();
        buffer.add(QuadGroups.DOUBLE_SIDED, quad(HIGHER_MODEL), NO_OCCLUSION);
        buffer.add(QuadGroups.DOUBLE_SIDED, quad(LOWER_MODEL), NO_OCCLUSION);

        CellMesh mesh = buffer.freeze(KEY, OccupancyMask.EMPTY).withGrandchildren(GRANDCHILDREN).readingBelow(true)
                .lackingColumns();

        assertEquals(18, mesh.neededModelCount());
    }

    @Test
    void aMeshWithoutQuadsNeedsNoModel() {
        assertEquals(0, CellMesh.empty(KEY).neededModelCount());
    }

    private static long quad(int modelId) {
        return Quad.of(Quad.data(0, modelId, 0), 0, 0, 0, 0, 1, 1);
    }
}
