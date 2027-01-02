package com.eminus.render.tree;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.EdgeMask;
import com.eminus.cell.FaceMask;
import com.eminus.cell.FarDistance;
import com.eminus.cell.OccupancyMask;
import com.eminus.cell.cache.CellCache;
import com.eminus.cell.cache.CellHandle;
import com.eminus.mesh.output.CellMesh;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.output.TreeState;
import com.eminus.render.tree.rig.FakeBuilds;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.rig.TestTrees;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.store.FakeCellStore;
import com.eminus.work.WorkerHarness;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class TreeManagerSettledTest {
    private static final int WORKER_THREAD_COUNT = 1;
    private static final long AWAIT_MILLIS = 10_000L;
    private static final long POLL_MILLIS = 5L;
    private static final int RING_COLUMNS = 5;
    private static final int ONE_CELL = 1;
    private static final int CELL_X = 1;
    private static final int CELL_Z = 3;
    private static final long KEY = CellKey.pack(DetailLevel.MAX, CELL_X, 0, CELL_Z);
    private static final long CHILD = CellKey.child(KEY, 0);
    private static final double EYE_X = CELL_X * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL + 256.0;
    private static final double EYE_Y = 100.0;
    private static final double ABOVE_THE_CELL_Y = 2.0 * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL;
    private static final double EYE_Z = CELL_Z * FarDistance.BLOCKS_PER_TOP_LEVEL_CELL + 256.0;
    private static final double ONE_BLOCK = 1.0;
    private static final int FIRST_OCTANT = 0b1;
    private static final int NEWER_QUAD_COUNT = 3;
    private static final int ONE_BUILDING = 1;
    private static final int NONE_REQUESTED = 0;

    private final FakeCellStore store = new FakeCellStore();
    private final WorkerHarness harness = new WorkerHarness(WORKER_THREAD_COUNT);
    private final CellCache cache = new CellCache(store, handle -> { }, () -> 0L);
    private final FakeBuilds builds = new FakeBuilds();
    private final TreeManager manager =
            TestTrees.start(builds, new TreeExtent(new CellFrame(0), 1, DetailLevel.MAX - 1));
    private long sequence;

    @AfterEach
    void stopEverything() {
        manager.stop();
        harness.close();
    }

    @Test
    void aRebuildOfADrawnNodeLeavesTheTreeSettled() throws Exception {
        settleRing(CellMesh.empty(KEY));

        FakeBuilds.Call rebuild = rebuildKey();
        TreeState during = awaitQuietState(far());

        assertEquals(KEY, rebuild.key());
        assertEquals(ONE_BUILDING, during.buildingNodeCount());
        assertTrue(during.isSettled());
    }

    @Test
    void aRevisedMeshWaitingForTheRenderThreadLeavesTheTreeSettled() throws Exception {
        settleRing(CellMesh.empty(KEY));
        FakeBuilds.Call rebuild = rebuildKey();
        awaitQuietState(far());

        manager.meshed(CellMesh.empty(KEY), rebuild.request());
        TreeState waiting = snapshot();

        assertTrue(waiting.isBatchWaiting());
        assertTrue(waiting.isSettled());
    }

    @Test
    void aFirstMeshInFlightLeavesTheTreeUnsettled() throws Exception {
        Map<Long, Long> roots = startRing(far());
        for (Map.Entry<Long, Long> root : roots.entrySet()) {
            if (root.getKey() != KEY) {
                manager.meshed(CellMesh.empty(root.getKey()), root.getValue());
            }
        }

        TreeState during = awaitQuietState(far());

        assertEquals(ONE_BUILDING, during.buildingNodeCount());
        assertFalse(during.isSettled());
    }

    @Test
    void aRebuildOfAMeshLackingColumnsLeavesTheTreeUnsettled() throws Exception {
        settleRing(CellMesh.empty(KEY).lackingColumns());

        rebuildKey();
        TreeState during = awaitQuietState(far());

        assertEquals(ONE_BUILDING, during.buildingNodeCount());
        assertFalse(during.isSettled());
    }

    @Test
    void aRevisionThatChangesOccupancyLeavesTheTreeUnsettledUntilWalked() throws Exception {
        settleRing(CellMesh.empty(KEY));
        FakeBuilds.Call rebuild = rebuildKey();
        awaitQuietState(far());

        manager.meshed(TestMeshes.of(KEY, FIRST_OCTANT), rebuild.request());
        TreeState unwalked = snapshot();

        assertTrue(unwalked.isWalkPending());
        assertFalse(unwalked.isSettled());
    }

    @Test
    void aRebuildOfAStaleNodeLeavesTheTreeUnsettled() throws Exception {
        Map<Long, Long> roots = startRing(close(EYE_X));
        for (Map.Entry<Long, Long> root : roots.entrySet()) {
            manager.meshed(root.getKey() == KEY ? TestMeshes.of(KEY, FIRST_OCTANT) : CellMesh.empty(root.getKey()),
                    root.getValue());
        }

        manager.frame(close(EYE_X + ONE_BLOCK));
        FakeBuilds.Call child = builds.take();
        assertEquals(CHILD, child.key());
        manager.meshed(TestMeshes.of(CHILD, FIRST_OCTANT), child.request());
        assertTrue(awaitQuietState(close(EYE_X + 2 * ONE_BLOCK)).isSettled());

        change(open(KEY), FIRST_OCTANT);
        builds.takeRelease();
        manager.frame(farAbove());
        FakeBuilds.Call rebuild = builds.take();
        TreeState during = awaitQuietState(farAbove());

        assertEquals(KEY, rebuild.key());
        assertEquals(ONE_BUILDING, during.buildingNodeCount());
        assertFalse(during.isSettled());

        manager.meshed(TestMeshes.of(KEY, FIRST_OCTANT, NEWER_QUAD_COUNT), rebuild.request());
        assertTrue(awaitQuietState(farAbove()).isSettled());
    }

    private Map<Long, Long> startRing(CameraFrame camera) {
        manager.frame(camera);
        Map<Long, Long> roots = new HashMap<>();
        for (int column = 0; column < RING_COLUMNS; column++) {
            FakeBuilds.Call call = builds.take();
            roots.put(call.key(), call.request());
        }

        return roots;
    }

    private void settleRing(CellMesh keyMesh) throws Exception {
        Map<Long, Long> roots = startRing(far());
        for (Map.Entry<Long, Long> root : roots.entrySet()) {
            manager.meshed(root.getKey() == KEY ? keyMesh : CellMesh.empty(root.getKey()), root.getValue());
        }

        assertTrue(awaitQuietState(far()).isSettled());
    }

    private FakeBuilds.Call rebuildKey() {
        change(open(KEY), OccupancyMask.EMPTY);
        return builds.take();
    }

    private void change(CellHandle handle, int occupancy) {
        manager.changed(handle, FaceMask.NONE, EdgeMask.NONE, occupancy, ++sequence);
    }

    private CellHandle open(long key) {
        return harness.call(() -> cache.open(key));
    }

    private TreeState awaitQuietState(CameraFrame camera) throws Exception {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        manager.frame(camera);
        TreeState state = snapshot();
        while ((state.isBatchWaiting() || state.isWalkPending() || state.lastRequested() != NONE_REQUESTED)
                && System.currentTimeMillis() < deadlineMillis) {
            manager.getBatches().take();
            manager.frame(camera);
            sleep();
            state = snapshot();
        }

        assertFalse(state.isBatchWaiting());
        assertFalse(state.isWalkPending());
        assertEquals(NONE_REQUESTED, state.lastRequested());
        return state;
    }

    private TreeState snapshot() throws Exception {
        return manager.snapshot().get(AWAIT_MILLIS, TimeUnit.MILLISECONDS);
    }

    private static CameraFrame far() {
        return FakeCameras.everything(EYE_X, EYE_Y, EYE_Z, ONE_CELL, FakeCameras.FAR_PIXELS_PER_BLOCK);
    }

    private static CameraFrame close(double x) {
        return FakeCameras.everything(x, EYE_Y, EYE_Z, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private static CameraFrame farAbove() {
        return FakeCameras.everything(EYE_X, ABOVE_THE_CELL_Y, EYE_Z, ONE_CELL, FakeCameras.FAR_PIXELS_PER_BLOCK);
    }

    private static void sleep() {
        try {
            Thread.sleep(POLL_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
