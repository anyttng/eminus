package com.eminus.render.tree.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.TreeHorizon;

import org.junit.jupiter.api.Test;

class TreeTraversalArrivalTest {
    private static final int CELL = DetailLevel.blocksPerCell(DetailLevel.MAX);
    private static final double INSIDE = CELL / 2.0;
    private static final double AWAY = -1_000.0;
    private static final int FAR_CELLS = 4;
    private static final int BUDGET = 8;
    private static final int NO_OUT_OF_VIEW = 0;
    private static final int LOWEST_BELOW_TOP = DetailLevel.MAX - 1;
    private static final int LOWEST_TWO_BELOW_TOP = DetailLevel.MAX - 2;
    private static final int FIRST_OCTANT = 0b1;
    private static final int FIRST_TWO_OCTANTS = 0b11;
    private static final int LEAF_OCCUPANCY = 0b1;
    private static final long FIRST_BUILD = 1L;
    private static final int SETTLING_WALKS = 4;

    private final NodeTable nodes = new NodeTable(NodeTable.CAPACITY);
    private final TreeTraversal traversal =
            new TreeTraversal(nodes, new TreeExtent(new CellFrame(0), 1, LOWEST_BELOW_TOP), new TreeHorizon());
    private final TreeTraversal deeper =
            new TreeTraversal(nodes, new TreeExtent(new CellFrame(0), 1, LOWEST_TWO_BELOW_TOP), new TreeHorizon());
    private final long rootKey = CellKey.pack(DetailLevel.MAX, 0, 0, 0);
    private long walk;
    private long sequence;

    @Test
    void anOctantAChangeFillsUnderANodeThatGaveWayArrivesUntilItsChildIsMeshed() {
        TreeNode root = givenWayRoot();

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        walk(traversal, inside());
        assertCounts(traversal, 0, 1);

        walk(traversal, inside());
        assertCounts(traversal, 0, 1);

        meshAll();
        walk(traversal, inside());
        assertCounts(traversal, 0, 0);
    }

    @Test
    void anOctantARebuiltMeshBringsToANodeThatGaveWayArrives() {
        TreeNode root = givenWayRoot();

        root.meshed(TestMeshes.summary(rootKey, FIRST_TWO_OCTANTS));
        walk(traversal, inside());

        assertCounts(traversal, 0, 1);
    }

    @Test
    void anOctantAChangeFillsWhileTheChildrenStandInForAStaleNodeArrives() {
        TreeNode root = givenWayRoot();
        root.markStale();
        walk(traversal, away());

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        walk(traversal, inside());

        assertCounts(traversal, 0, 1);
    }

    @Test
    void anOctantAChangeFillsArrivesWhileTheNodeHasShownOnlyItsOlderMesh() {
        TreeNode root = givenWayRoot();
        walk(traversal, away());

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        walk(traversal, away());
        walk(traversal, inside());

        assertCounts(traversal, 0, 1);
    }

    @Test
    void anOctantTheNodeHasShownInARebuiltMeshWaits() {
        TreeNode root = givenWayRoot();
        walk(traversal, away());

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        root.meshed(TestMeshes.summary(rootKey, FIRST_TWO_OCTANTS));
        walk(traversal, away());
        walk(traversal, inside());

        assertCounts(traversal, 1, 0);
    }

    @Test
    void anOctantAChangeFillsDuringTheFirstBuildArrives() {
        TreeNode root = nodes.root(rootKey);
        root.startBuild(FIRST_BUILD, false, false);

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        root.meshed(TestMeshes.summary(rootKey, FIRST_OCTANT));
        walk(traversal, inside());

        assertCounts(traversal, 1, 1);
    }

    @Test
    void anOctantAChangeVacatesNoLongerArrives() {
        TreeNode root = givenWayRoot();

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        walk(traversal, inside());
        root.tryChangeOccupancy(FIRST_OCTANT, ++sequence);
        walk(traversal, inside());

        assertCounts(traversal, 0, 0);
    }

    @Test
    void anOctantOfTheFirstMeshWaits() {
        meshedRoot(FIRST_TWO_OCTANTS);

        walk(traversal, inside());
        assertCounts(traversal, 2, 0);

        walk(traversal, inside());
        assertCounts(traversal, 2, 0);
    }

    @Test
    void aMeshedChildRefusedAfterItsOctantWasVacatedAndFilledAgainWaits() {
        meshedRoot(FIRST_TWO_OCTANTS);
        walk(traversal, inside());
        meshAll();
        walk(traversal, inside());
        TreeNode root = nodes.get(rootKey);

        root.tryChangeOccupancy(FIRST_OCTANT, ++sequence);
        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        root.getChild(1).refused();
        walk(traversal, inside());

        assertCounts(traversal, 1, 0);
    }

    @Test
    void aChildLostAfterItWasMeshedWaits() {
        TreeNode root = givenWayRoot();

        nodes.remove(root.getChild(0), removed -> { });
        walk(traversal, inside());

        assertCounts(traversal, 1, 0);
    }

    @Test
    void theOctantsOfAChildBuiltUnderAnArrivalArriveUntilTheirOwnChildrenAreMeshed() {
        TreeNode root = meshedRoot(FIRST_OCTANT);
        for (int settling = 0; settling < SETTLING_WALKS; settling++) {
            walk(deeper, inside());
            meshAll();
        }

        assertCounts(deeper, 0, 0);

        root.tryChangeOccupancy(FIRST_TWO_OCTANTS, ++sequence);
        walk(deeper, inside());
        assertCounts(deeper, 0, 1);

        meshAll();
        walk(deeper, inside());
        assertCounts(deeper, 0, 1);

        meshAll();
        walk(deeper, inside());
        assertCounts(deeper, 0, 0);
    }

    private TreeNode givenWayRoot() {
        TreeNode root = meshedRoot(FIRST_OCTANT);
        walk(traversal, inside());
        meshAll();
        walk(traversal, inside());
        assertCounts(traversal, 0, 0);
        return root;
    }

    private TreeNode meshedRoot(int occupancy) {
        TreeNode root = nodes.root(rootKey);
        root.meshed(TestMeshes.summary(rootKey, occupancy));
        return root;
    }

    private void meshAll() {
        for (TreeNode node : List.copyOf(nodes.getAll())) {
            if (node.getMesh() == null) {
                node.meshed(TestMeshes.summary(node.getKey(), LEAF_OCCUPANCY));
            }
        }
    }

    private void walk(TreeTraversal walker, CameraFrame camera) {
        walker.walk(nodes.getRoots(), camera, BUDGET, NO_OUT_OF_VIEW, ++walk);
        walker.list(camera);
    }

    private static void assertCounts(TreeTraversal walker, int waiting, int arriving) {
        assertEquals(waiting, walker.getWaitingInViewCount());
        assertEquals(arriving, walker.getArrivingInViewCount());
    }

    private static CameraFrame inside() {
        return FakeCameras.everything(INSIDE, INSIDE, INSIDE, FAR_CELLS, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private static CameraFrame away() {
        return FakeCameras.everything(AWAY, INSIDE, INSIDE, FAR_CELLS, FakeCameras.FAR_PIXELS_PER_BLOCK);
    }
}
