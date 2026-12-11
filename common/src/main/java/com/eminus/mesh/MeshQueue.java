package com.eminus.mesh;

import java.util.Comparator;
import java.util.PriorityQueue;

import org.jspecify.annotations.Nullable;

public final class MeshQueue {
    static final double DELAY_NANOS_PER_PIXEL = 1.0e10;

    private static final double LONGEST_DELAY_NANOS = 1.0e15;
    private static final int RETRY_DELAY_FACTOR = 2;
    private static final Comparator<Waiting> ORDER = Comparator.comparing((Waiting waiting) -> !waiting.isInView())
            .thenComparing(waiting -> !waiting.task().isFirstMesh())
            .thenComparingLong(Waiting::deadlineNanos)
            .thenComparingLong(Waiting::arrival);

    private final PriorityQueue<Waiting> waiting = new PriorityQueue<>(ORDER);

    private long arrivalCount;

    private record Waiting(MeshTask task, boolean isInView, long deadlineNanos, long arrival) {
    }

    static long deadlineNanos(MeshTask task) {
        float priority = task.priority();
        double delayNanos = priority > 0.0F ? DELAY_NANOS_PER_PIXEL / priority : DELAY_NANOS_PER_PIXEL * -priority;
        if (task.isRetried()) {
            delayNanos *= RETRY_DELAY_FACTOR;
        }

        return task.waitingSinceNanos() + (long) Math.min(delayNanos, LONGEST_DELAY_NANOS);
    }

    public synchronized void add(MeshTask task) {
        waiting.add(new Waiting(task, task.priority() > 0.0F, deadlineNanos(task), arrivalCount++));
    }

    public synchronized @Nullable MeshTask poll() {
        Waiting next = waiting.poll();
        return next == null ? null : next.task();
    }

    public synchronized int getSize() {
        return waiting.size();
    }
}
