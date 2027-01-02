package com.eminus.render.tree.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.OccupancyMask;
import com.eminus.handoff.DrawnReach;
import com.eminus.handoff.NearField;
import com.eminus.handoff.NearSections;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.TreeHorizon;

import org.junit.jupiter.api.Test;

class TreeTraversalNearFieldTest {
    private static final int CELL = DetailLevel.blocksPerCell(DetailLevel.MAX);
    private static final int CELL_CHUNKS = CELL / NearSections.SECTION_BLOCKS;
    private static final double INSIDE = CELL / 2.0;
    private static final int EYE_SECTION = CELL_CHUNKS / 2;
    private static final int FAR_CELLS = 4;
    private static final int NEXT_CELL = 1;
    private static final int ALL_OCTANTS = 0xFF;
    private static final int NO_OUT_OF_VIEW = 0;
    private static final long WALK = 7L;
    private static final int RENDER_DISTANCE_CHUNKS = 2 * CELL_CHUNKS;
    private static final int HELD_RADIUS_CHUNKS = RENDER_DISTANCE_CHUNKS + 1;

    private final NodeTable nodes = new NodeTable(NodeTable.CAPACITY);
    private final TreeTraversal traversal =
            new TreeTraversal(nodes, new TreeExtent(new CellFrame(0), 1, DetailLevel.MIN), new TreeHorizon());

    @Test
    void theBudgetGoesToAPlaceTheGameDoesNotDrawBeforeTheColumnUnderTheCamera() {
        meshedRoot(CellKey.pack(DetailLevel.MAX, 0, 0, 0));
        TreeNode beside = meshedRoot(CellKey.pack(DetailLevel.MAX, NEXT_CELL, 0, 0));
        CameraFrame camera = FakeCameras.withNearField(
                FakeCameras.everything(INSIDE, INSIDE, INSIDE, FAR_CELLS, FakeCameras.CLOSE_PIXELS_PER_BLOCK),
                nearFieldHoldingTheCellUnderTheCamera());

        traversal.walk(nodes.getRoots(), camera, OccupancyMask.OCTANT_COUNT, NO_OUT_OF_VIEW, WALK);

        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        for (TreeNode requested : traversal.getRequested()) {
            assertSame(beside, requested.getParent());
        }
    }

    private TreeNode meshedRoot(long key) {
        TreeNode root = nodes.root(key);
        root.meshed(TestMeshes.summary(key, ALL_OCTANTS));
        return root;
    }

    private static NearField nearFieldHoldingTheCellUnderTheCamera() {
        return NearField.of(EYE_SECTION, EYE_SECTION, HELD_RADIUS_CHUNKS,
                (chunkX, chunkZ) -> chunkX >= 0 && chunkX < CELL_CHUNKS && chunkZ >= 0 && chunkZ < CELL_CHUNKS,
                new DrawnReach.ViewDistance(EYE_SECTION, EYE_SECTION, EYE_SECTION, RENDER_DISTANCE_CHUNKS));
    }
}
