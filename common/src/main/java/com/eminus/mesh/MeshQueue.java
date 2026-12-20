package com.eminus.mesh;

import java.util.Comparator;
import java.util.Iterator;
import java.util.PriorityQueue;

import org.jspecify.annotations.Nullable;

public final class MeshQueue {
    static final double DELAY_NANOS_PER_PIXEL = 1.0e10;

    private static final double LONGEST_DELAY_NANOS = 1.0e15;
    private static final int RETRY_DELAY_FACTOR = 2;
    private static final Comparator<Waiting> ORDER = Comparator.comparing((Waiting waiting) -> !waiting.isInView())
            .thenComparing(waiting -> waiting.task().isDrawnByGame())
            .thenComparing(waiting -> !waiting.task().isFirstMesh())
            .thenComparingLong(Waiting::deadlineNanos)
            .thenComparingLong(Waiting::arrival);

    private final PriorityQueue<Waiting> waiting = new PriorityQueue<>(ORDER);

    private @Nullable Waiting leading;
    private long leadKey;
    private long leadRequest = MeshTask.NO_REQUEST;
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
        Waiting added = new Waiting(task, task.priority() > 0.0F, deadlineNanos(task), arrivalCount++);
        if (leading == null && isLead(task)) {
            leading = added;
        } else {
            waiting.add(added);
        }
    }

    public synchronized void leadTask(long key, long request) {
        if (key == leadKey && request == leadRequest) {
            return;
        }

        leadKey = key;
        leadRequest = request;
        if (leading != null) {
            waiting.add(leading);
            leading = null;
        }

        if (request == MeshTask.NO_REQUEST) {
            return;
        }

        Iterator<Waiting> queued = waiting.iterator();
        while (queued.hasNext()) {
            Waiting candidate = queued.next();
            if (isLead(candidate.task())) {
                queued.remove();
                leading = candidate;
                return;
            }
        }
    }

    public synchronized @Nullable MeshTask poll() {
        Waiting led = leading;
        leading = null;
        Waiting next = led != null ? led : waiting.poll();
        return next == null ? null : next.task();
    }

    public synchronized int getSize() {
        return leading == null ? waiting.size() : waiting.size() + 1;
    }

    private boolean isLead(MeshTask task) {
        return task.request() != MeshTask.NO_REQUEST && task.request() == leadRequest && task.key() == leadKey;
    }
}
