package com.eminus.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.eminus.cell.CellKey;

import org.junit.jupiter.api.Test;

class MeshQueueTest {
    private static final float SMALL = 10.0F;
    private static final float LARGE = 500.0F;
    private static final float HORIZON_ROOT = 60.0F;
    private static final long ROOTS_QUEUED_NANOS = 1_000_000_000L;
    private static final long CHILD_QUEUED_NANOS = 2_000_000_000L;

    @Test
    void aLargerPriorityRunsFirstWhateverItsLevel() {
        MeshQueue queue = new MeshQueue();
        MeshTask farRoot = task(CellKey.pack(4, 1, 2, 3), SMALL);
        MeshTask nearFine = task(CellKey.pack(1, 1, 2, 3), LARGE);

        queue.add(farRoot);
        queue.add(nearFine);

        assertEquals(nearFine, queue.poll());
        assertEquals(farRoot, queue.poll());
    }

    @Test
    void aRetriedTaskRunsAfterTheFreshTasksOfItsPriority() {
        MeshQueue queue = new MeshQueue();
        MeshTask retried = task(CellKey.pack(2, 0, 0, 0), SMALL).retry();
        MeshTask fresh = task(CellKey.pack(2, 9, 9, 9), SMALL);

        queue.add(retried);
        queue.add(fresh);

        assertEquals(fresh, queue.poll());
        assertEquals(retried, queue.poll());
    }

    @Test
    void aRetriedTaskKeepsItsPriorityAndStillRunsBeforeASmallerOne() {
        MeshQueue queue = new MeshQueue();
        MeshTask retriedLarge = task(CellKey.pack(1, 0, 0, 0), LARGE).retry();
        MeshTask freshSmall = task(CellKey.pack(3, 0, 0, 0), SMALL);

        queue.add(freshSmall);
        queue.add(retriedLarge);

        assertEquals(retriedLarge, queue.poll());
        assertEquals(freshSmall, queue.poll());
    }

    @Test
    void tasksOfOnePriorityComeBackInTheOrderTheyArrived() {
        MeshQueue queue = new MeshQueue();
        MeshTask first = MeshTask.fresh(CellKey.pack(1, 1, 0, 0));
        MeshTask second = MeshTask.fresh(CellKey.pack(4, 2, 0, 0));
        MeshTask third = MeshTask.fresh(CellKey.pack(0, 3, 0, 0));

        queue.add(first);
        queue.add(second);
        queue.add(third);

        assertEquals(first, queue.poll());
        assertEquals(second, queue.poll());
        assertEquals(third, queue.poll());
    }

    @Test
    void anOlderSmallerTaskRunsBeforeANewerLargerOnceItsDelayHasPassed() {
        MeshQueue queue = new MeshQueue();
        MeshTask older = queuedAt(CellKey.pack(0, 1, 0, 0), 100.0F, 0L);
        MeshTask newer = queuedAt(CellKey.pack(2, 1, 0, 0), 1000.0F, 200_000_000L);

        queue.add(newer);
        queue.add(older);

        assertEquals(older, queue.poll());
        assertEquals(newer, queue.poll());
    }

    @Test
    void aChildWhosePlaceWaitedSinceBeforeTheRootsRunsAheadOfThemThoughQueuedLater() {
        MeshQueue queue = new MeshQueue();
        MeshTask root = queuedAt(CellKey.pack(4, 9, 0, 0), HORIZON_ROOT, ROOTS_QUEUED_NANOS);
        MeshTask child = queuedAt(CellKey.pack(0, 1, 0, 0), LARGE, ROOTS_QUEUED_NANOS - 1);

        queue.add(root);
        queue.add(child);

        assertEquals(child, queue.poll());
        assertEquals(root, queue.poll());
    }

    @Test
    void aRetriedChildKeepsTheTimeItsPlaceHasWaitedAndStaysAheadOfTheRoots() {
        MeshQueue queue = new MeshQueue();
        MeshTask root = queuedAt(CellKey.pack(4, 9, 0, 0), HORIZON_ROOT, ROOTS_QUEUED_NANOS);
        MeshTask retried = queuedAt(CellKey.pack(0, 1, 0, 0), LARGE, ROOTS_QUEUED_NANOS - 1).retry();

        queue.add(root);
        queue.add(retried);

        assertEquals(retried, queue.poll());
        assertEquals(root, queue.poll());
    }

    @Test
    void aPlaceTheGameDrawsWaitsBehindARootItDoesNotDrawThoughItsPlaceWaitedLonger() {
        MeshQueue queue = new MeshQueue();
        MeshTask root = queuedAt(CellKey.pack(4, 9, 0, 0), HORIZON_ROOT, CHILD_QUEUED_NANOS);
        MeshTask underPlayer = drawnByGameAt(CellKey.pack(0, 1, 0, 0), LARGE, ROOTS_QUEUED_NANOS);

        queue.add(underPlayer);
        queue.add(root);

        assertEquals(root, queue.poll());
        assertEquals(underPlayer, queue.poll());
    }

    @Test
    void aChildWhosePlaceWentEmptyAfterTheRootsWaitsBehindThoseOverdue() {
        MeshQueue queue = new MeshQueue();
        MeshTask root = queuedAt(CellKey.pack(4, 9, 0, 0), HORIZON_ROOT, ROOTS_QUEUED_NANOS);
        MeshTask child = queuedAt(CellKey.pack(0, 1, 0, 0), LARGE, CHILD_QUEUED_NANOS);

        queue.add(child);
        queue.add(root);

        assertEquals(root, queue.poll());
        assertEquals(child, queue.poll());
    }

    @Test
    void anOutOfViewTaskRunsAfterEveryInViewTaskHoweverLongItWaits() {
        MeshQueue queue = new MeshQueue();
        MeshTask outOfView = queuedAt(CellKey.pack(1, 1, 0, 0), -0.01F, 0L);
        MeshTask horizon = queuedAt(CellKey.pack(4, 1, 0, 0), 0.001F, 1_000_000_000L);

        queue.add(outOfView);
        queue.add(horizon);

        assertEquals(horizon, queue.poll());
        assertEquals(outOfView, queue.poll());
    }

    @Test
    void aRebuildOfADrawnCellWaitsBehindAFillWhateverItsDeadline() {
        MeshQueue queue = new MeshQueue();
        MeshTask fill = queuedAt(CellKey.pack(0, 4, 0, 0), SMALL, true, 0L);
        MeshTask rebuild = queuedAt(CellKey.pack(1, 1, 0, 0), LARGE, false, 1_000_000L);

        queue.add(rebuild);
        queue.add(fill);

        assertEquals(fill, queue.poll());
        assertEquals(rebuild, queue.poll());
    }

    @Test
    void anInViewRebuildStillRunsBeforeAnOutOfViewFill() {
        MeshQueue queue = new MeshQueue();
        MeshTask outOfViewFill = queuedAt(CellKey.pack(0, 4, 0, 0), -SMALL, true, 0L);
        MeshTask inViewRebuild = queuedAt(CellKey.pack(1, 1, 0, 0), SMALL, false, 1_000_000L);

        queue.add(outOfViewFill);
        queue.add(inViewRebuild);

        assertEquals(inViewRebuild, queue.poll());
        assertEquals(outOfViewFill, queue.poll());
    }

    @Test
    void aLedTaskLeavesBeforeTasksOfItsTierWithEarlierDeadlines() {
        MeshQueue queue = new MeshQueue();
        MeshTask overdue = requested(CellKey.pack(0, 1, 0, 0), 1L, LARGE, 0L);
        MeshTask front = requested(CellKey.pack(0, 2, 0, 0), 2L, SMALL, CHILD_QUEUED_NANOS);

        queue.add(overdue);
        queue.add(front);
        queue.leadTask(front.key(), front.request());

        assertEquals(front, queue.poll());
        assertEquals(overdue, queue.poll());
    }

    @Test
    void aTaskAddedAfterItWasNamedLeadsToo() {
        MeshQueue queue = new MeshQueue();
        MeshTask overdue = requested(CellKey.pack(0, 1, 0, 0), 1L, LARGE, 0L);
        MeshTask front = requested(CellKey.pack(0, 2, 0, 0), 2L, SMALL, CHILD_QUEUED_NANOS);

        queue.add(overdue);
        queue.leadTask(front.key(), front.request());
        queue.add(front.retry());

        assertEquals(front.retry(), queue.poll());
        assertEquals(overdue, queue.poll());
    }

    @Test
    void aTaskNoLongerLedReturnsToItsOrder() {
        MeshQueue queue = new MeshQueue();
        MeshTask overdue = requested(CellKey.pack(0, 1, 0, 0), 1L, LARGE, 0L);
        MeshTask former = requested(CellKey.pack(0, 2, 0, 0), 2L, SMALL, CHILD_QUEUED_NANOS);

        queue.add(overdue);
        queue.add(former);
        queue.leadTask(former.key(), former.request());
        queue.leadTask(former.key(), MeshTask.NO_REQUEST);

        assertEquals(2, queue.getSize());
        assertEquals(overdue, queue.poll());
        assertEquals(former, queue.poll());
    }

    @Test
    void aLeadNamingAnotherRequestOfTheSameCellMovesNothing() {
        MeshQueue queue = new MeshQueue();
        MeshTask overdue = requested(CellKey.pack(0, 1, 0, 0), 1L, LARGE, 0L);
        MeshTask stale = requested(CellKey.pack(0, 2, 0, 0), 2L, SMALL, CHILD_QUEUED_NANOS);

        queue.add(overdue);
        queue.add(stale);
        queue.leadTask(stale.key(), stale.request() + 1L);

        assertEquals(overdue, queue.poll());
        assertEquals(stale, queue.poll());
    }

    @Test
    void anEmptyQueueAnswersWithNothingAndKeepsItsSizeStraight() {
        MeshQueue queue = new MeshQueue();
        assertNull(queue.poll());

        queue.add(MeshTask.fresh(CellKey.pack(0, 0, 0, 0)));
        assertEquals(1, queue.getSize());

        queue.poll();
        assertEquals(0, queue.getSize());
        assertNull(queue.poll());
    }

    private static MeshTask task(long key, float priority) {
        return MeshTask.carrying(key, null, 0, MeshTask.NO_REQUEST, priority, true, System.nanoTime(), false);
    }

    private static MeshTask requested(long key, long request, float priority, long queued) {
        return new MeshTask(key, false, null, 0, request, priority, true, queued, false);
    }

    private static MeshTask queuedAt(long key, float priority, long queued) {
        return queuedAt(key, priority, true, queued);
    }

    private static MeshTask queuedAt(long key, float priority, boolean isFirstMesh, long queued) {
        return new MeshTask(key, false, null, 0, MeshTask.NO_REQUEST, priority, isFirstMesh, queued, false);
    }

    private static MeshTask drawnByGameAt(long key, float priority, long queued) {
        return new MeshTask(key, false, null, 0, MeshTask.NO_REQUEST, priority, true, queued, true);
    }
}
