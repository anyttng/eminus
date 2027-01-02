package com.eminus.render.tree;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FarDistance;
import com.eminus.render.tree.node.NodeRow;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.output.TreeBatch;
import com.eminus.render.tree.rig.FakeBuilds;
import com.eminus.render.tree.rig.FakeCameras;
import com.eminus.render.tree.rig.TestMeshes;
import com.eminus.render.tree.rig.TestTrees;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TreeManagerPublishTest {
    private static final int RING_COLUMNS = 5;
    private static final int ONE_CELL = 1;
    private static final int ONE_OCTANT = 0b1;
    private static final double EYE = FarDistance.BLOCKS_PER_TOP_LEVEL_CELL / 2.0;
    private static final double EYE_Y = 100.0;
    private static final long KEY = CellKey.pack(DetailLevel.MAX, 0, 0, 0);
    private static final int DESCRIBED_ROW_COUNT = 20_000;
    private static final int QUEUED_DESCRIBE_COUNT = 64;
    private static final long AWAIT_MILLIS = 3_000L;
    private static final long POLL_MILLIS = 5L;
    private static final int MODEL_COUNT = 40;

    private final FakeBuilds builds = new FakeBuilds();
    private final TreeManager manager =
            TestTrees.start(builds, new TreeExtent(new CellFrame(0), 1, DetailLevel.MAX - 1));

    @AfterEach
    void stopEverything() {
        manager.stop();
    }

    @Test
    void aMeshIsPublishedWhileTheQueueNeverEmpties() throws InterruptedException {
        manager.frame(FakeCameras.everything(EYE, EYE_Y, EYE, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK));
        Map<Long, Long> roots = new HashMap<>();
        for (int column = 0; column < RING_COLUMNS; column++) {
            FakeBuilds.Call call = builds.take();
            roots.put(call.key(), call.request());
        }

        assertNotNull(await(), "The first walk's batch was not published.");
        manager.getBatches().take();

        AtomicBoolean flooding = new AtomicBoolean(true);
        CountDownLatch filled = new CountDownLatch(1);
        Thread flood = new Thread(() -> keepQueued(flooding, filled));
        flood.start();
        try {
            assertTrue(filled.await(AWAIT_MILLIS, TimeUnit.MILLISECONDS), "The tree's queue was never filled.");
            manager.meshed(TestMeshes.of(KEY, ONE_OCTANT), roots.get(KEY));
            assertNotNull(await(), "No batch was published within " + AWAIT_MILLIS
                    + " ms while the tree's queue kept " + QUEUED_DESCRIBE_COUNT + " messages waiting.");
        } finally {
            flooding.set(false);
            flood.join();
        }
    }

    @Test
    void aMeshWaitsUntilItsModelsAreCovered() {
        manager.frame(FakeCameras.everything(EYE, EYE_Y, EYE, ONE_CELL, FakeCameras.CLOSE_PIXELS_PER_BLOCK));
        Map<Long, Long> roots = new HashMap<>();
        for (int column = 0; column < RING_COLUMNS; column++) {
            FakeBuilds.Call call = builds.take();
            roots.put(call.key(), call.request());
        }

        assertNotNull(await(), "The first walk's batch was not published.");
        manager.getBatches().take();

        manager.modelsCovered(MODEL_COUNT - 1);
        manager.meshed(TestMeshes.naming(KEY, ONE_OCTANT, MODEL_COUNT - 1), roots.get(KEY));
        manager.snapshot().join();
        TreeBatch early = manager.getBatches().getPublished();
        assertFalse(early != null && isCarrying(early, KEY), "A mesh naming model " + (MODEL_COUNT - 1)
                + " was published while only " + (MODEL_COUNT - 1) + " models were covered.");

        manager.modelsCovered(MODEL_COUNT);
        assertTrue(awaitCarrying(KEY), "The mesh did not land within " + AWAIT_MILLIS + " ms once its "
                + MODEL_COUNT + " models were covered.");
    }

    private boolean awaitCarrying(long key) {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        while (System.currentTimeMillis() < deadlineMillis) {
            TreeBatch published = await();
            if (published != null && isCarrying(published, key)) {
                return true;
            }

            manager.getBatches().take();
        }

        return false;
    }

    private static boolean isCarrying(TreeBatch batch, long key) {
        return batch.meshes().stream().anyMatch(mesh -> mesh.key() == key);
    }

    private void keepQueued(AtomicBoolean flooding, CountDownLatch filled) {
        List<long[]> rows = new ArrayList<>();
        for (int row = 0; row < DESCRIBED_ROW_COUNT; row++) {
            rows.add(new long[NodeRow.FIELD_COUNT]);
        }

        Deque<CompletableFuture<List<long[]>>> queued = new ArrayDeque<>();
        while (flooding.get()) {
            if (queued.size() < QUEUED_DESCRIBE_COUNT) {
                queued.add(manager.describe(rows));
            } else {
                filled.countDown();
                queued.poll().join();
            }
        }
    }

    private TreeBatch await() {
        long deadlineMillis = System.currentTimeMillis() + AWAIT_MILLIS;
        while (manager.getBatches().getPublished() == null && System.currentTimeMillis() < deadlineMillis) {
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return null;
            }
        }

        return manager.getBatches().getPublished();
    }
}
