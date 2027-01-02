package com.eminus.render.tree.walk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.OccupancyMask;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.arena.ArenaDemand;
import com.eminus.render.tree.node.NodeTable;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.node.TreeNode;
import com.eminus.render.tree.output.RenderList;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.render.tree.view.ProjectedSize;
import com.eminus.render.tree.view.TreeHorizon;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class TreeTraversalTest {
    private static final int CELL = DetailLevel.blocksPerCell(DetailLevel.MAX);
    private static final double INSIDE = CELL / 2.0;
    private static final double BEHIND = -1_000.0;
    private static final int FAR_CELLS = 4;
    private static final int ONE_CELL = 1;
    private static final int FIVE_CELLS = 5;
    private static final int BUDGET = 8;
    private static final int SMALL_BUDGET = 3;
    private static final long WALK = 7L;
    private static final int TWO_OCTANTS = 0b11;
    private static final int TWO_CORNERS = 0b101;
    private static final int BETWEEN_OCTANT = 1;
    private static final int CORNERS_AND_BETWEEN = 0b111;
    private static final int ALL_OCTANTS = 0xFF;
    private static final int LOWEST_IS_TOP = DetailLevel.MAX;
    private static final int TINY_TABLE = 1;
    private static final int NEXT_CELL = 1;
    private static final int EYE_CELL_Y = 2;
    private static final int EAST_OCTANTS = 0b1010;
    private static final int NO_OUT_OF_VIEW = 0;
    private static final double PAST_THE_EDGE_BLOCKS = 32.0;
    private static final int ROOTS_AND_ONE_CHILD = 3;
    private static final float SPYGLASS_ZOOM = 10.0F;
    private static final float WIDER_FOV = 1.5F;
    private static final float HALF_THRESHOLD = 0.5F;
    private static final float QUARTER_ABOVE_THRESHOLD = 1.25F;
    private static final int LOWEST_BELOW_TOP = DetailLevel.MAX - 1;
    private static final int LEAF_OCCUPANCY = 0b1;
    private static final double BAND_MIDDLE = (1.0 + ArenaDemand.PREFETCH_SHARE) / 2.0;

    private final NodeTable nodes = new NodeTable(NodeTable.CAPACITY);
    private final TreeExtent extent = new TreeExtent(new CellFrame(0), 1, DetailLevel.MIN);
    private final TreeTraversal traversal = new TreeTraversal(nodes, extent, new TreeHorizon());
    private final TreeTraversal leaves =
            new TreeTraversal(nodes, new TreeExtent(new CellFrame(0), 1, LOWEST_BELOW_TOP), new TreeHorizon());
    private final long rootKey = CellKey.pack(DetailLevel.MAX, 0, 0, 0);

    @Test
    void aNodeOutsideTheFrustumIsListedButUnseen() {
        TreeNode root = meshedRoot(rootKey, OccupancyMask.EMPTY);

        RenderList behind = listed(traversal, nodes.getRoots(), FakeCameras.looking(BEHIND, INSIDE, INSIDE,
                -1.0F, 0.0F, 0.0F, FAR_CELLS, FakeCameras.FAR_PIXELS_PER_BLOCK), BUDGET, NO_OUT_OF_VIEW, WALK);
        assertEquals(List.of(root.getMesh()), behind.meshes());
        assertEquals(0L, root.getLastSeen());

        RenderList ahead = listed(traversal, nodes.getRoots(), FakeCameras.looking(BEHIND, INSIDE, INSIDE,
                1.0F, 0.0F, 0.0F, FAR_CELLS, FakeCameras.FAR_PIXELS_PER_BLOCK), BUDGET, NO_OUT_OF_VIEW, WALK);
        assertEquals(List.of(root.getMesh()), ahead.meshes());
        assertEquals(WALK, root.getLastSeen());
    }

    @Test
    void aNodeBeyondTheFarRenderDistanceIsAbsent() {
        TreeNode root = meshedRoot(CellKey.pack(DetailLevel.MAX, FIVE_CELLS, 0, 0), OccupancyMask.EMPTY);

        assertTrue(listed(traversal, nodes.getRoots(), far(ONE_CELL), BUDGET, NO_OUT_OF_VIEW, WALK).meshes().isEmpty());
        assertEquals(List.of(root.getMesh()), listed(traversal, nodes.getRoots(), far(FIVE_CELLS), BUDGET, NO_OUT_OF_VIEW, WALK).meshes());
    }

    @Test
    void aLargeNodeWithoutChildrenRequestsThemOnceAndDrawsNothingMeanwhile() {
        meshedRoot(rootKey, TWO_OCTANTS);

        RenderList first = listed(traversal, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        assertTrue(first.meshes().isEmpty());
        assertEquals(List.of(CellKey.child(rootKey, 0), CellKey.child(rootKey, 1)),
                traversal.getRequested().stream().map(TreeNode::getKey).toList());

        RenderList second = listed(traversal, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1);
        assertTrue(second.meshes().isEmpty());
        assertTrue(traversal.getRequested().isEmpty());
    }

    @Test
    void aChildWhosePlaceNeverShowedAnythingWaitsSinceItsParentDid() {
        TreeNode root = meshedRoot(rootKey, TWO_OCTANTS);

        traversal.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);

        assertEquals(2, traversal.getRequested().size());
        for (TreeNode child : traversal.getRequested()) {
            assertEquals(root.getEmptySinceNanos(), child.getEmptySinceNanos());
        }
    }

    @Test
    void aChildUnderAParentShownLastWalkWaitsOnlySinceItsOwnRequest() {
        TreeNode root = meshedRoot(rootKey, TWO_OCTANTS);
        RenderList shown = listed(traversal, nodes.getRoots(), FakeCameras.looking(BEHIND, INSIDE, INSIDE,
                -1.0F, 0.0F, 0.0F, FAR_CELLS, FakeCameras.FAR_PIXELS_PER_BLOCK), BUDGET, NO_OUT_OF_VIEW, WALK);
        assertEquals(List.of(root.getMesh()), shown.meshes());
        long beforeRequestNanos = System.nanoTime();

        traversal.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1);

        assertEquals(2, traversal.getRequested().size());
        for (TreeNode child : traversal.getRequested()) {
            assertTrue(child.getEmptySinceNanos() >= beforeRequestNanos);
        }
    }

    @Test
    void requestsNeverExceedTheBudget() {
        meshedRoot(rootKey, ALL_OCTANTS);

        traversal.walk(nodes.getRoots(), inside(), SMALL_BUDGET, NO_OUT_OF_VIEW, WALK);
        assertEquals(SMALL_BUDGET, traversal.getRequested().size());

        traversal.walk(nodes.getRoots(), inside(), SMALL_BUDGET, NO_OUT_OF_VIEW, WALK + 1);
        assertEquals(SMALL_BUDGET, traversal.getRequested().size());

        traversal.walk(nodes.getRoots(), inside(), SMALL_BUDGET, NO_OUT_OF_VIEW, WALK + 2);
        assertEquals(OccupancyMask.OCTANT_COUNT - 2 * SMALL_BUDGET, traversal.getRequested().size());

        traversal.walk(nodes.getRoots(), inside(), SMALL_BUDGET, NO_OUT_OF_VIEW, WALK + 3);
        assertTrue(traversal.getRequested().isEmpty());
    }

    @Test
    void eachChildDrawsAsItLandsAndTheParentNever() {
        meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        assertEquals(2, children.size());

        MeshSummary first = TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY);
        children.get(0).meshed(first);
        assertEquals(List.of(first), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1).meshes());

        MeshSummary second = TestMeshes.summary(children.get(1).getKey(), LEAF_OCCUPANCY);
        children.get(1).meshed(second);
        assertEquals(List.of(first, second), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 2).meshes());
    }

    @Test
    void aBlankChildUnderAnOccupiedOctantKeepsTheParentDrawnUntilItMeshesWithData() {
        TreeNode root = meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        MeshSummary first = TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY);
        children.get(0).meshed(first);
        children.get(1).meshed(TestMeshes.summary(children.get(1).getKey(), OccupancyMask.EMPTY));

        assertEquals(List.of(root.getMesh()), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1).meshes());

        MeshSummary second = TestMeshes.summary(children.get(1).getKey(), LEAF_OCCUPANCY);
        children.get(1).meshed(second);
        assertEquals(List.of(first, second), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 2).meshes());
    }

    @Test
    void aChildMissingColumnsItsParentHoldsKeepsTheParentDrawnUntilItIsMeshedWhole() {
        TreeNode root = meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        MeshSummary first = TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY);
        children.get(0).meshed(first);
        children.get(1).meshed(TestMeshes.of(children.get(1).getKey(), LEAF_OCCUPANCY).lackingColumns().summary());

        assertEquals(List.of(root.getMesh()), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1).meshes());

        MeshSummary second = TestMeshes.summary(children.get(1).getKey(), LEAF_OCCUPANCY);
        children.get(1).meshed(second);
        assertEquals(List.of(first, second), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 2).meshes());
    }

    @Test
    void theChildrenOfANodeWaitingForTheRestAreSeenByTheWalk() {
        meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        children.get(0).meshed(TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY));

        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1);

        assertEquals(WALK + 1, children.get(0).getLastSeen());
        assertEquals(WALK + 1, children.get(1).getLastSeen());
    }

    @Test
    void theChildrenOfADescendedNodeBeyondTheFarRenderDistanceAreSeenByTheWalk() {
        long edgeKey = CellKey.pack(DetailLevel.MAX, NEXT_CELL, 0, 0);
        meshedRoot(edgeKey, ALL_OCTANTS);
        CameraFrame atEdge = FakeCameras.everything(0.0, INSIDE, INSIDE, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
        leaves.walk(nodes.getRoots(), atEdge, BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        assertEquals(OccupancyMask.OCTANT_COUNT, children.size());
        for (TreeNode child : children) {
            child.meshed(TestMeshes.summary(child.getKey(), LEAF_OCCUPANCY));
        }

        leaves.walk(nodes.getRoots(), atEdge, BUDGET, NO_OUT_OF_VIEW, WALK + 1);

        for (TreeNode child : children) {
            assertEquals(WALK + 1, child.getLastSeen());
        }
    }

    @Test
    void underArenaPressureAWalkRequestsNothingAndIsNotStarved() {
        TreeNode root = meshedRoot(rootKey, ALL_OCTANTS);

        RenderList list = listed(traversal, nodes.getRoots(), FakeCameras.underPressure(inside()), BUDGET, NO_OUT_OF_VIEW, WALK);

        assertEquals(List.of(root.getMesh()), list.meshes());
        assertTrue(traversal.getRequested().isEmpty());
        assertFalse(traversal.isStarved());
    }

    @Test
    void aDescendedNodeKeepsItsReadyChildrenWhenAnOctantFillsIn() {
        TreeNode root = meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        MeshSummary first = TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY);
        MeshSummary second = TestMeshes.summary(children.get(1).getKey(), LEAF_OCCUPANCY);
        children.get(0).meshed(first);
        children.get(1).meshed(second);
        assertEquals(List.of(first, second), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1).meshes());

        root.meshed(TestMeshes.summary(rootKey, CORNERS_AND_BETWEEN));
        RenderList filled = listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 2);

        assertEquals(List.of(CellKey.child(rootKey, BETWEEN_OCTANT)),
                leaves.getRequested().stream().map(TreeNode::getKey).toList());
        assertEquals(List.of(first, second), filled.meshes());
    }

    @Test
    void aDescendedNodeThatLosesAChildDrawsItselfUntilTheChildReturns() {
        TreeNode root = meshedRoot(rootKey, TWO_CORNERS);
        leaves.walk(nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        MeshSummary first = TestMeshes.summary(children.get(0).getKey(), LEAF_OCCUPANCY);
        MeshSummary second = TestMeshes.summary(children.get(1).getKey(), LEAF_OCCUPANCY);
        children.get(0).meshed(first);
        children.get(1).meshed(second);
        assertEquals(List.of(first, second), listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1).meshes());

        nodes.remove(children.get(0), removed -> { });

        assertEquals(List.of(root.getMesh()), listed(leaves, nodes.getRoots(), FakeCameras.underPressure(inside()), BUDGET,
                NO_OUT_OF_VIEW, WALK + 2).meshes());
    }

    @Test
    void theBudgetGoesToTheNodeLargestOnScreenWhateverTheWalkOrder() {
        TreeNode next = meshedRoot(CellKey.pack(DetailLevel.MAX, NEXT_CELL, 0, 0), ALL_OCTANTS);
        TreeNode under = meshedRoot(rootKey, ALL_OCTANTS);
        assertSame(next, nodes.getRoots().iterator().next());

        traversal.walk(nodes.getRoots(), inside(), OccupancyMask.OCTANT_COUNT, NO_OUT_OF_VIEW, WALK);

        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        for (int index = 0; index < OccupancyMask.OCTANT_COUNT; index++) {
            assertSame(under, traversal.getRequested().get(index).getParent());
            assertEquals(ProjectedSize.CONTAINS_CAMERA, traversal.getRequestedPriority(index));
        }

        assertTrue(traversal.isStarved());
    }

    @Test
    void theBudgetGoesToTheColumnUnderTheCameraBeforeANodeLargerOnScreenBesideIt() {
        TreeNode beside = meshedRoot(CellKey.pack(DetailLevel.MAX, NEXT_CELL, EYE_CELL_Y, 0), ALL_OCTANTS);
        TreeNode deep = meshedRoot(rootKey, ALL_OCTANTS);
        CameraFrame above = FakeCameras.everything(INSIDE, EYE_CELL_Y * CELL + INSIDE, INSIDE, FAR_CELLS,
                FakeCameras.CLOSE_PIXELS_PER_BLOCK);

        traversal.walk(nodes.getRoots(), above, OccupancyMask.OCTANT_COUNT, NO_OUT_OF_VIEW, WALK);

        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        for (TreeNode requested : traversal.getRequested()) {
            assertSame(deep, requested.getParent());
        }

        assertFalse(beside.missingOctants() == OccupancyMask.EMPTY);
    }

    @Test
    void aDrawnNodeIsMarkedTowardsEveryNeighborDrawnAtAnotherLevel() {
        TreeNode split = meshedRoot(rootKey, EAST_OCTANTS);
        long wholeKey = CellKey.pack(DetailLevel.MAX, NEXT_CELL, 0, 0);
        meshedRoot(wholeKey, OccupancyMask.EMPTY);

        RenderList before = listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK);
        assertTrue(before.meshes().isEmpty());
        List<TreeNode> children = List.copyOf(leaves.getRequested());
        for (TreeNode child : children) {
            child.meshed(TestMeshes.summary(child.getKey(), LEAF_OCCUPANCY));
        }

        RenderList after = listed(leaves, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK + 1);

        assertFalse(after.meshes().contains(split.getMesh()));
        assertEquals(1 << Direction.WEST.get3DDataValue(), after.borderFaces(wholeKey));
        for (TreeNode child : children) {
            assertEquals(1 << Direction.EAST.get3DDataValue(), after.borderFaces(child.getKey()));
        }
    }

    @Test
    void aSmallNodeDrawsItselfWithoutRequesting() {
        TreeNode root = meshedRoot(rootKey, ALL_OCTANTS);

        RenderList list = listed(traversal, nodes.getRoots(),
                FakeCameras.everything(BEHIND, INSIDE, INSIDE, FAR_CELLS, FakeCameras.FAR_PIXELS_PER_BLOCK),
                BUDGET, NO_OUT_OF_VIEW, WALK);

        assertEquals(List.of(root.getMesh()), list.meshes());
        assertTrue(traversal.getRequested().isEmpty());
    }

    @Test
    void aNarrowerCameraFovRefinesANodeTheSetFovLeavesWhole() {
        TreeNode root = meshedRoot(rootKey, ALL_OCTANTS);
        CameraFrame set = behindAt(HALF_THRESHOLD);

        assertEquals(List.of(root.getMesh()), listed(traversal, nodes.getRoots(), set, BUDGET, NO_OUT_OF_VIEW, WALK).meshes());
        assertTrue(traversal.getRequested().isEmpty());

        traversal.walk(nodes.getRoots(), FakeCameras.zoomed(set, set.pixelsPerBlock() * SPYGLASS_ZOOM), BUDGET,
                NO_OUT_OF_VIEW, WALK + 1);
        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        for (TreeNode child : traversal.getRequested()) {
            assertSame(root, child.getParent());
        }
    }

    @Test
    void aWiderCameraFovWalksAsTheSetFov() {
        meshedRoot(rootKey, ALL_OCTANTS);
        NodeTable widerNodes = new NodeTable(NodeTable.CAPACITY);
        TreeTraversal widerTraversal = new TreeTraversal(widerNodes, extent, new TreeHorizon());
        widerNodes.root(rootKey).meshed(TestMeshes.summary(rootKey, ALL_OCTANTS));
        CameraFrame set = behindAt(QUARTER_ABOVE_THRESHOLD);
        CameraFrame wider = FakeCameras.zoomed(set, set.pixelsPerBlock() / WIDER_FOV);

        RenderList setList = listed(traversal, nodes.getRoots(), set, BUDGET, NO_OUT_OF_VIEW, WALK);
        RenderList widerList = listed(widerTraversal, widerNodes.getRoots(), wider, BUDGET, NO_OUT_OF_VIEW, WALK);

        assertEquals(set.pixelsPerBlock(), wider.inViewPixelsPerBlock());
        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        assertEquals(meshKeys(setList), meshKeys(widerList));
        assertEquals(keys(traversal.getRequested()), keys(widerTraversal.getRequested()));
    }

    @Test
    void theOutOfViewPassMeasuresWithTheSetFovUnderAZoom() {
        meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), OccupancyMask.EMPTY);
        float halfThreshold = (float) (FakeCameras.THRESHOLD_PIXELS * PAST_THE_EDGE_BLOCKS / CELL * HALF_THRESHOLD);
        CameraFrame set = FakeCameras.looking(CELL + PAST_THE_EDGE_BLOCKS, INSIDE, INSIDE, 1.0F, 0.0F, 0.0F, FAR_CELLS,
                halfThreshold);

        traversal.walk(nodes.getRoots(), set, BUDGET, BUDGET, WALK);
        List<TreeNode> setRequested = List.copyOf(traversal.getOutOfViewRequested());
        traversal.walk(nodes.getRoots(), FakeCameras.zoomed(set, halfThreshold * SPYGLASS_ZOOM), BUDGET, BUDGET,
                WALK + 1);

        assertTrue(setRequested.isEmpty());
        assertTrue(traversal.getOutOfViewRequested().isEmpty());
        assertTrue(traversal.getRequested().isEmpty());
    }

    @Test
    void nothingSubdividesBelowTheLowestStoredLevel() {
        TreeTraversal capped = new TreeTraversal(nodes, new TreeExtent(new CellFrame(0), 1, LOWEST_IS_TOP),
                new TreeHorizon());
        TreeNode root = meshedRoot(rootKey, ALL_OCTANTS);

        assertEquals(List.of(root.getMesh()), listed(capped, nodes.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK).meshes());
        assertTrue(capped.getRequested().isEmpty());
    }

    @Test
    void anExhaustedTableRefusesRequestsQuietly() {
        NodeTable tiny = new NodeTable(TINY_TABLE);
        TreeTraversal starved = new TreeTraversal(tiny, extent, new TreeHorizon());
        TreeNode root = tiny.root(rootKey);
        root.meshed(TestMeshes.summary(rootKey, ALL_OCTANTS));

        assertEquals(List.of(root.getMesh()), listed(starved, tiny.getRoots(), inside(), BUDGET, NO_OUT_OF_VIEW, WALK).meshes());
        assertTrue(starved.getRequested().isEmpty());
        assertEquals(0, tiny.free());
    }

    @Test
    void anOutOfViewNodeWaitsUntilEveryInViewCandidateIsServed() {
        meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), ALL_OCTANTS);

        traversal.walk(nodes.getRoots(), turnedAway(), SMALL_BUDGET, BUDGET + SMALL_BUDGET, WALK);

        assertEquals(SMALL_BUDGET, traversal.getRequested().size());
        assertTrue(traversal.isStarved());
        assertTrue(traversal.getOutOfViewRequested().isEmpty());
    }

    @Test
    void anOutOfViewNodeTakesOnlyTheBudgetTheInViewListLeft() {
        TreeNode behind = meshedRoot(rootKey, ALL_OCTANTS);
        TreeNode ahead = meshedRoot(aheadKey(), ALL_OCTANTS);

        traversal.walk(nodes.getRoots(), turnedAway(), BUDGET + SMALL_BUDGET, BUDGET + SMALL_BUDGET, WALK);

        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        for (TreeNode child : traversal.getRequested()) {
            assertSame(ahead, child.getParent());
        }

        assertEquals(SMALL_BUDGET, traversal.getOutOfViewRequested().size());
        for (int index = 0; index < SMALL_BUDGET; index++) {
            assertSame(behind, traversal.getOutOfViewRequested().get(index).getParent());
            assertTrue(traversal.getOutOfViewSizePixels(index) > FakeCameras.THRESHOLD_PIXELS);
        }

        assertFalse(traversal.isStarved());
    }

    @Test
    void anOutOfViewNodeInTheBuiltAheadBandHasItsChildrenRequested() {
        meshedRoot(rootKey, ALL_OCTANTS);
        CameraFrame away = FakeCameras.looking(BEHIND, INSIDE, INSIDE, -1.0F, 0.0F, 0.0F, FAR_CELLS,
                (float) (FakeCameras.THRESHOLD_PIXELS * -BEHIND / CELL * BAND_MIDDLE));

        traversal.walk(nodes.getRoots(), away, BUDGET, BUDGET, WALK);

        assertTrue(traversal.getRequested().isEmpty());
        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getOutOfViewRequested().size());
    }

    @Test
    void withNoBudgetLeftNothingOutOfViewIsRequested() {
        meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), ALL_OCTANTS);

        traversal.walk(nodes.getRoots(), turnedAway(), BUDGET, BUDGET, WALK);
        assertEquals(OccupancyMask.OCTANT_COUNT, traversal.getRequested().size());
        assertTrue(traversal.getOutOfViewRequested().isEmpty());

        traversal.walk(nodes.getRoots(), turnedAway(), BUDGET, NO_OUT_OF_VIEW, WALK + 1);
        assertTrue(traversal.getOutOfViewRequested().isEmpty());
    }

    @Test
    void theOutOfViewPassDescendsWithoutMarkingAnyNodeSeen() {
        TreeNode behind = meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), OccupancyMask.EMPTY);
        traversal.walk(nodes.getRoots(), turnedAway(), BUDGET, BUDGET, WALK);
        List<TreeNode> children = List.copyOf(traversal.getOutOfViewRequested());
        assertEquals(OccupancyMask.OCTANT_COUNT, children.size());
        for (TreeNode child : children) {
            child.meshed(TestMeshes.summary(child.getKey(), ALL_OCTANTS));
        }

        traversal.walk(nodes.getRoots(), turnedAway(), BUDGET, BUDGET, WALK + 1);

        assertEquals(BUDGET, traversal.getOutOfViewRequested().size());
        for (TreeNode grandchild : traversal.getOutOfViewRequested()) {
            assertTrue(children.contains(grandchild.getParent()));
        }

        assertEquals(0L, behind.getLastSeen());
        for (TreeNode child : children) {
            assertEquals(0L, child.getLastSeen());
        }
    }

    @Test
    void anOutOfViewNodeIsListedThroughTheChildrenItHasWithoutRequestingOrSeeingThem() {
        TreeNode behind = meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), OccupancyMask.EMPTY);
        List<MeshSummary> children = meshedChildren(behind);

        RenderList list = listed(leaves, nodes.getRoots(), turnedAway(), BUDGET, NO_OUT_OF_VIEW, WALK);

        assertTrue(list.meshes().containsAll(children));
        assertFalse(list.meshes().contains(behind.getMesh()));
        assertTrue(leaves.getRequested().isEmpty());
        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            assertEquals(0L, behind.getChild(octant).getLastSeen());
        }
    }

    @Test
    void aListRedrawnAfterAnEvictionDrawsTheParentOfTheEvictedChildren() {
        TreeNode behind = meshedRoot(rootKey, ALL_OCTANTS);
        meshedRoot(aheadKey(), OccupancyMask.EMPTY);
        List<MeshSummary> children = meshedChildren(behind);
        leaves.walk(nodes.getRoots(), turnedAway(), BUDGET, NO_OUT_OF_VIEW, WALK);

        nodes.remove(behind.getChild(0), removed -> { });
        RenderList relisted = leaves.list(FakeCameras.underPressure(turnedAway()));

        assertTrue(relisted.meshes().contains(behind.getMesh()));
        for (MeshSummary child : children) {
            assertFalse(relisted.meshes().contains(child));
        }
    }

    @Test
    void aFullTableStopsTheOutOfViewPassWithoutStarving() {
        NodeTable small = new NodeTable(ROOTS_AND_ONE_CHILD);
        TreeTraversal limited = new TreeTraversal(small, extent, new TreeHorizon());
        small.root(rootKey).meshed(TestMeshes.summary(rootKey, ALL_OCTANTS));
        small.root(aheadKey()).meshed(TestMeshes.summary(aheadKey(), OccupancyMask.EMPTY));

        limited.walk(small.getRoots(), turnedAway(), BUDGET, BUDGET, WALK);

        assertEquals(1, limited.getOutOfViewRequested().size());
        assertFalse(limited.isStarved());
    }

    private static RenderList listed(TreeTraversal walker, Collection<TreeNode> roots, CameraFrame camera, int budget,
            int outOfViewBudget, long walk) {
        walker.walk(roots, camera, budget, outOfViewBudget, walk);
        return walker.list(camera);
    }

    private static long aheadKey() {
        return CellKey.pack(DetailLevel.MAX, NEXT_CELL, 0, 0);
    }

    private static CameraFrame turnedAway() {
        return FakeCameras.looking(CELL + PAST_THE_EDGE_BLOCKS, INSIDE, INSIDE, 1.0F, 0.0F, 0.0F, FAR_CELLS,
                FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private TreeNode meshedRoot(long key, int occupancy) {
        TreeNode root = nodes.root(key);
        root.meshed(TestMeshes.summary(key, occupancy));
        return root;
    }

    private List<MeshSummary> meshedChildren(TreeNode parent) {
        List<MeshSummary> meshes = new ArrayList<>();
        for (int octant = 0; octant < OccupancyMask.OCTANT_COUNT; octant++) {
            TreeNode child = nodes.child(parent, octant);
            MeshSummary mesh = TestMeshes.summary(child.getKey(), LEAF_OCCUPANCY);
            child.meshed(mesh);
            meshes.add(mesh);
        }

        return meshes;
    }

    private static CameraFrame inside() {
        return FakeCameras.everything(INSIDE, INSIDE, INSIDE, FAR_CELLS, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private static List<Long> meshKeys(RenderList list) {
        return list.meshes().stream().map(MeshSummary::key).toList();
    }

    private static List<Long> keys(List<TreeNode> requested) {
        return requested.stream().map(TreeNode::getKey).toList();
    }

    private static CameraFrame behindAt(float thresholds) {
        return FakeCameras.everything(BEHIND, INSIDE, INSIDE, FAR_CELLS,
                (float) (FakeCameras.THRESHOLD_PIXELS * -BEHIND / CELL * thresholds));
    }

    private static CameraFrame far(int farCells) {
        return FakeCameras.everything(INSIDE, INSIDE, INSIDE, farCells, FakeCameras.FAR_PIXELS_PER_BLOCK);
    }
}
