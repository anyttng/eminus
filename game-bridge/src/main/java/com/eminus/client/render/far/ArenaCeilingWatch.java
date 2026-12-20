package com.eminus.client.render.far;

import java.util.OptionalLong;
import java.util.function.Supplier;

import com.eminus.Eminus;
import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Sparse;

import org.jspecify.annotations.Nullable;

public final class ArenaCeilingWatch {
    private static final long READ_PERIOD_NANOS = 1_000_000_000L;
    private static final long BYTES_PER_MIB = 1L << 20;

    private final Capabilities device;
    private final long wantedBytes;
    private final @Nullable Sparse sparse;
    private final long arenaBytes;
    private long nextReadNanos;

    private ArenaCeilingWatch(Capabilities device, long wantedBytes, @Nullable Sparse sparse, long arenaBytes) {
        this.device = device;
        this.wantedBytes = wantedBytes;
        this.sparse = sparse;
        this.arenaBytes = arenaBytes;
        nextReadNanos = System.nanoTime() + READ_PERIOD_NANOS;
    }

    static @Nullable ArenaCeilingWatch of(Capabilities device, long wantedBytes, @Nullable Sparse sparse,
            long arenaBytes) {
        long unboundBytes = ArenaBudget.bytes(wantedBytes, ArenaBudget.ceiling(device, OptionalLong.empty(), 0L),
                sparse);
        return arenaBytes < unboundBytes ? new ArenaCeilingWatch(device, wantedBytes, sparse, arenaBytes) : null;
    }

    public boolean isArenaSparse() {
        return sparse != null;
    }

    public boolean hasMemoryReturned(long nowNanos, long heldBytes, Supplier<OptionalLong> deviceFreeBytes) {
        if (nowNanos - nextReadNanos < 0) {
            return false;
        }

        nextReadNanos = nowNanos + READ_PERIOD_NANOS;
        OptionalLong freeBytes = deviceFreeBytes.get();
        long bytes = ArenaBudget.bytes(wantedBytes, ArenaBudget.ceiling(device, freeBytes, heldBytes), sparse);
        if (bytes <= arenaBytes) {
            return false;
        }

        Eminus.LOGGER.info("Free video memory reads {} MiB with the arena's {} MiB: the geometry arena of {} MiB"
                + " can take {} MiB", freeBytes.orElse(0L) / BYTES_PER_MIB, heldBytes / BYTES_PER_MIB,
                arenaBytes / BYTES_PER_MIB, bytes / BYTES_PER_MIB);
        return true;
    }
}
