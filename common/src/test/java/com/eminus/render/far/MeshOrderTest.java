package com.eminus.render.far;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.tree.output.RenderList;

import org.junit.jupiter.api.Test;

class MeshOrderTest {
    private static final int LEVEL = 0;
    private static final int ONE_QUAD = 1;
    private static final int NO_QUADS = 0;
    private static final int NO_OCCUPANCY = 0;
    private static final boolean HAS_MISSING_COLUMNS = true;
    private static final double CAMERA_X = 16.0;
    private static final double CAMERA_Y = 16.0;
    private static final double CAMERA_Z = 16.0;
    private static final double NEXT_CELL_X = 48.0;

    private final CellFrame frame = new CellFrame(0);
    private final MeshOrder order = new MeshOrder();
    private final MeshSummary near = translucent(CellKey.pack(LEVEL, 0, 0, 0));
    private final MeshSummary middle = translucent(CellKey.pack(LEVEL, 2, 0, 0));
    private final MeshSummary far = translucent(CellKey.pack(LEVEL, 5, 0, 0));

    @Test
    void nearCellsAreOrderedBeforeFarOnes() {
        update(list(middle, far, near));

        assertEquals(List.of(near, middle, far), order.getMeshes());
        assertEquals(1, order.takeSortCount());
    }

    @Test
    void aCellWithoutTranslucentQuadsKeepsItsPlaceAmongTheMeshes() {
        MeshSummary opaque = opaque(CellKey.pack(LEVEL, 1, 0, 0));

        update(list(far, opaque, near));

        assertEquals(List.of(near, opaque, far), order.getMeshes());
    }

    @Test
    void theTranslucentSubsetRunsFarthestFirstAndLeavesTheOpaqueCellsOut() {
        MeshSummary opaque = opaque(CellKey.pack(LEVEL, 1, 0, 0));

        update(list(near, opaque, far));

        assertEquals(List.of(far, near), order.getTranslucent());
    }

    @Test
    void aCoarseCellSortsByItsOwnCenter() {
        MeshSummary coarse = translucent(CellKey.pack(2, 1, 0, 0));

        update(list(coarse, far));

        assertEquals(List.of(far, coarse), order.getMeshes());
    }

    @Test
    void aStillCameraSortsOnlyOnce() {
        RenderList walked = list(near, far);

        update(walked);
        assertEquals(1, order.takeSortCount());

        update(walked);
        assertEquals(0, order.takeSortCount());
    }

    @Test
    void crossingACellResorts() {
        RenderList walked = list(near, far);

        update(walked);
        order.takeSortCount();

        order.update(walked, frame, NEXT_CELL_X, CAMERA_Y, CAMERA_Z);

        assertEquals(1, order.takeSortCount());
    }

    @Test
    void movingInsideOneCellDoesNotResort() {
        RenderList walked = list(near, far);

        update(walked);
        order.takeSortCount();

        order.update(walked, frame, CAMERA_X + 1.0, CAMERA_Y, CAMERA_Z);

        assertEquals(0, order.takeSortCount());
    }

    @Test
    void aRenderListWithNewMembersResorts() {
        update(list(near, far));
        order.takeSortCount();

        update(list(near, far, middle));

        assertEquals(1, order.takeSortCount());
        assertEquals(List.of(near, middle, far), order.getMeshes());
    }

    @Test
    void aNewRenderListOverTheSameMembersDoesNotResort() {
        update(list(near, far));
        order.takeSortCount();

        update(list(near, far));

        assertEquals(0, order.takeSortCount());
    }

    @Test
    void aRenderListEmptiedOfItsMembersOrdersNothing() {
        update(list(near, far));
        order.takeSortCount();

        update(list());

        assertEquals(1, order.takeSortCount());
        assertEquals(List.of(), order.getMeshes());
        assertEquals(List.of(), order.getTranslucent());
    }

    private void update(RenderList walked) {
        order.update(walked, frame, CAMERA_X, CAMERA_Y, CAMERA_Z);
    }

    private static RenderList list(MeshSummary... meshes) {
        return new RenderList(List.of(meshes));
    }

    private static MeshSummary translucent(long key) {
        return new MeshSummary(key, NO_OCCUPANCY, ONE_QUAD, ONE_QUAD, !HAS_MISSING_COLUMNS);
    }

    private static MeshSummary opaque(long key) {
        return new MeshSummary(key, NO_OCCUPANCY, ONE_QUAD, NO_QUADS, !HAS_MISSING_COLUMNS);
    }
}
