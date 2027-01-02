package com.eminus.render.tree.walk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.output.RenderList;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.TreeHorizon;

import org.junit.jupiter.api.Test;

class TreeTraversalHiddenHoldTest {
    private static final int TWO_ROOTS_HIGH = 2;
    private static final int LOWEST_LEVEL = DetailLevel.MAX - 2;
    private static final int FAR_CELLS = 4;
    private static final int BUDGET = 8;
    private static final int NO_OUT_OF_VIEW = 0;
    private static final long WALK = 7L;
    private static final double EYE_X = 128.0;
    private static final double EYE_Y = 280.0;
    private static final double EYE_Z = 128.0;
    private static final int HALF = DetailLevel.VOXELS_PER_SIDE / 2;
    private static final int BOTTOM_OCTANT = OccupancyMask.octantOf(0, 0, 0);
    private static final int TOP_OCTANT = OccupancyMask.octantOf(0, HALF, 0);
    private static final int FAR_TOP_OCTANT = OccupancyMask.octantOf(HALF, HALF, HALF);
    private static final int ONE_OCTANT = OccupancyMask.set(OccupancyMask.EMPTY, BOTTOM_OCTANT);

    private final NodeTable nodes = new NodeTable(NodeTable.CAPACITY);
    private final TreeTraversal traversal = new TreeTraversal(nodes,
            new TreeExtent(new CellFrame(0), TWO_ROOTS_HIGH, LOWEST_LEVEL), new TreeHorizon());

    private TreeNode waitingParent;
    private MeshSummary hidden;
    private MeshSummary underHidden;
    private MeshSummary farther;

    @Test
    void aCellNeverShownBelowAPlaceWaitingOutOfViewIsHidden() {
        stage();

        assertFalse(list().meshes().contains(hidden));
    }

    @Test
    void aCellNeverShownUnderACellHiddenBelowAPlaceWaitingOutOfViewWaitsForIt() {
        stage();

        assertFalse(list().meshes().contains(underHidden));
    }

    @Test
    void aCellNeverShownFartherInViewThanACellHiddenBelowAPlaceWaitingOutOfViewWaitsForIt() {
        stage();

        assertFalse(list().meshes().contains(farther));
    }

    @Test
    void withNothingWaitingAboveTheHiddenCellAllThreeShow() {
        stage();
        meshedChild(waitingParent, BOTTOM_OCTANT, ONE_OCTANT);

        RenderList listed = list();

        assertTrue(listed.meshes().contains(hidden));
        assertTrue(listed.meshes().contains(underHidden));
        assertTrue(listed.meshes().contains(farther));
    }

    private void stage() {
        TreeNode ground = meshedRoot(CellKey.pack(DetailLevel.MAX, 0, 0, 0),
                OccupancyMask.set(OccupancyMask.set(OccupancyMask.EMPTY, BOTTOM_OCTANT), TOP_OCTANT));
        TreeNode lower = meshedChild(ground, BOTTOM_OCTANT, OccupancyMask.set(OccupancyMask.EMPTY, FAR_TOP_OCTANT));
        TreeNode drawnWhole = meshedChild(ground, TOP_OCTANT, ONE_OCTANT);
        meshedChild(drawnWhole, BOTTOM_OCTANT, OccupancyMask.EMPTY);
        hidden = drawnWhole.getMesh();
        underHidden = meshedChild(lower, FAR_TOP_OCTANT, ONE_OCTANT).getMesh();

        TreeNode sky = meshedRoot(CellKey.pack(DetailLevel.MAX, 0, 1, 0), ONE_OCTANT);
        waitingParent = meshedChild(sky, BOTTOM_OCTANT, ONE_OCTANT);

        farther = meshedRoot(CellKey.pack(DetailLevel.MAX, 1, 0, 0), OccupancyMask.EMPTY).getMesh();
    }

    private RenderList list() {
        CameraFrame camera = FakeCameras.looking(EYE_X, EYE_Y, EYE_Z, 1.0F, 0.0F, 0.0F, FAR_CELLS,
                FakeCameras.CLOSE_PIXELS_PER_BLOCK);
        traversal.walk(nodes.getRoots(), camera, BUDGET, NO_OUT_OF_VIEW, WALK);
        return traversal.list(camera);
    }

    private TreeNode meshedRoot(long key, int occupancy) {
        TreeNode root = nodes.root(key);
        root.meshed(TestMeshes.summary(key, occupancy));
        return root;
    }

    private TreeNode meshedChild(TreeNode parent, int octant, int occupancy) {
        TreeNode child = nodes.child(parent, octant);
        child.meshed(TestMeshes.summary(child.getKey(), occupancy));
        return child;
    }
}
