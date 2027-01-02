package com.eminus.render.tree;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FarDistance;
import com.eminus.mesh.output.CellMesh;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.output.TreeState;
import com.eminus.render.tree.rig.FakeBuilds;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.rig.TestTrees;
import com.eminus.render.tree.view.CameraFrame;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TreeManagerFailureTest {
    private static final int RING_COLUMNS = 5;
    private static final int ONE_CELL = 1;
    private static final int ONE_OCTANT = 0b1;
    private static final double EYE = FarDistance.BLOCKS_PER_TOP_LEVEL_CELL / 2.0;
    private static final double EYE_Y = 100.0;
    private static final double ONE_BLOCK = 1.0;
    private static final long KEY = CellKey.pack(DetailLevel.MAX, 0, 0, 0);
    private static final long WEST = CellKey.pack(DetailLevel.MAX, -1, 0, 0);
    private static final long AWAIT_MILLIS = 10_000L;
    private static final long POLL_MILLIS = 5L;
    private static final long A_FEW_FRAMES_MILLIS = 100L;
    private static final int ONE_BUILDING = 1;
    private static final int NONE_BUILDING = 0;
    private static final int NONE_REQUESTED = 0;
    private static final long THIRD_WALK = 3L;

    private final FakeBuilds builds = new FakeBuilds();
    private final TreeManager manager =
            TestTrees.startWithShortRetry(builds, new TreeExtent(new CellFrame(0), 1, DetailLevel.MAX - 1));

    @AfterEach
    void stopEverything() {
        manager.stop();
    }

    @Test
    void aFailedBuildFreesItsNodeAndBudgetAndIsRequestedAgain() {
        FakeBuilds.Call child = requestTheChild();
        await(builds::isUrgent);

        manager.failed(child.key(), child.request());
        await(() -> !builds.isUrgent());

        FakeBuilds.Call again = keepWalkingUntilACall(close(EYE));
        assertEquals(child.key(), again.key());
        assertNotEquals(child.request(), again.request());
    }

    @Test
    void aFailureOfAnOlderRequestLeavesTheNewerBuildAlone() {
        FakeBuilds.Call child = requestTheChild();
        manager.failed(child.key(), child.request());
        FakeBuilds.Call again = keepWalkingUntilACall(close(EYE));

        manager.failed(child.key(), child.request());
        walkFor(TestTrees.PAST_THE_SHORT_RETRY_MILLIS, close(EYE));

        assertTrue(builds.isIdle());
        assertTrue(builds.isUrgent());
        manager.meshed(TestMeshes.of(again.key(), ONE_OCTANT), again.request());
        await(() -> !builds.isUrgent());
    }

    @Test
    void aFailedBuildWaitingForItsRetryLeavesTheTreeUnsettled() throws Exception {
        manager.frame(close(EYE));
        Map<Long, Long> roots = takeRoots();
        for (Map.Entry<Long, Long> root : roots.entrySet()) {
            manager.meshed(root.getKey() == KEY ? TestMeshes.of(KEY, ONE_OCTANT) : CellMesh.empty(root.getKey()),
                    root.getValue());
        }

        manager.frame(close(EYE));
        FakeBuilds.Call child = builds.take();
        manager.frame(close(EYE + ONE_BLOCK));
        await(() -> manager.getWalkCount() >= THIRD_WALK);
        TreeState before = awaitQuietState();
        assertEquals(ONE_BUILDING, before.buildingNodeCount());

        manager.failed(child.key(), child.request());
        TreeState during = awaitQuietState();
        assertEquals(NONE_BUILDING, during.buildingNodeCount());
        assertFalse(during.isSettled());
    }

    @Test
    void aFailedOutOfViewBuildIsRequestedAgainOutOfViewAndRaisesNoUrgency() {
        manager.frame(east());
        Map<Long, Long> roots = takeRoots();
        manager.meshed(CellMesh.empty(KEY), roots.get(KEY));
        manager.meshed(TestMeshes.of(WEST, ONE_OCTANT), roots.get(WEST));
        manager.frame(east());
        FakeBuilds.Call behind = builds.take();
        assertEquals(WEST, CellKey.parent(behind.key()));

        manager.failed(behind.key(), behind.request());
        FakeBuilds.Call again = keepWalkingUntilACall(east());
        assertEquals(behind.key(), again.key());

        walkFor(A_FEW_FRAMES_MILLIS, east());
        assertFalse(builds.isUrgent());
    }

    private FakeBuilds.Call requestTheChild() {
        manager.frame(close(EYE));
        Map<Long, Long> roots = takeRoots();

        assertFalse(builds.isUrgent());
        manager.meshed(TestMeshes.of(KEY, ONE_OCTANT), roots.get(KEY));
        manager.frame(close(EYE));
        return builds.take();
    }

    private Map<Long, Long> takeRoots() {
        Map<Long, Long> roots = new HashMap<>();
        for (int column = 0; column < RING_COLUMNS; column++) {
            FakeBuilds.Call call = builds.take();
            roots.put(call.key(), call.request());
        }

        return roots;
    }

    private FakeBuilds.Call keepWalkingUntilACall(CameraFrame camera) {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        while (builds.isIdle() && System.currentTimeMillis() < deadlineMillis) {
            manager.frame(camera);
            sleep();
        }

        return builds.take();
    }

    private void walkFor(long millis, CameraFrame camera) {
        long untilMillis = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < untilMillis) {
            manager.frame(camera);
            sleep();
        }
    }

    private TreeState awaitQuietState() throws Exception {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        TreeState state = snapshot();
        while ((state.isBatchWaiting() || state.isWalkPending() || state.lastRequested() != NONE_REQUESTED)
                && System.currentTimeMillis() < deadlineMillis) {
            manager.getBatches().take();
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

    private static CameraFrame close(double x) {
        return FakeCameras.everything(x, EYE_Y, EYE, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private static CameraFrame east() {
        return FakeCameras.looking(EYE, EYE_Y, EYE, 1.0F, 0.0F, 0.0F, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK);
    }

    private static void await(BooleanSupplier condition) {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadlineMillis) {
            sleep();
        }

        assertTrue(condition.getAsBoolean(), "The tree did not answer within " + AWAIT_MILLIS + " ms.");
    }

    private static void sleep() {
        try {
            Thread.sleep(POLL_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
