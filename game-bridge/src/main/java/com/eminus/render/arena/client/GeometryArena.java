package com.eminus.render.arena.client;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Sparse;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.SparseBuffer;
import com.eminus.gpu.buffer.Staging;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.mesh.output.CellMesh;
import com.eminus.render.arena.ArenaAllocator;
import com.eminus.render.arena.ArenaPages;
import com.eminus.render.arena.ArenaPressure;
import com.eminus.render.arena.ArenaSizing;
import com.eminus.render.arena.MeshSlot;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.backend.BackendSupport;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongIterator;

import org.jspecify.annotations.Nullable;

public final class GeometryArena implements MeshSlots, AutoCloseable {
    public static final Format QUAD_FORMAT = Format.RG32_UINT;

    private static final String LABEL = "eminus-geometry-arena";
    private static final Set<BufferUsage> USAGE =
            EnumSet.of(BufferUsage.VERTEX, BufferUsage.TEXEL, BufferUsage.COPY_SRC, BufferUsage.COPY_DST);
    private static final long WARNING_PERIOD_NANOS = 1_000_000_000L;
    private static final int MIB_SHIFT = 20;
    private static final int KIB_SHIFT = 10;
    private static final long PLAIN = 0L;

    private final Gpu gpu;
    private final @Nullable SparseBuffer sparseQuads;
    private final @Nullable ArenaPages pages;
    private final ArenaUploader uploader;
    private final Long2ObjectOpenHashMap<MeshSlot> held = new Long2ObjectOpenHashMap<>();
    private final ArenaPressure pressure = new ArenaPressure();

    private Buffer quads;
    private TexelView quadTexels;
    private long bytes;
    private long targetBytes;
    private ArenaAllocator allocator;
    private MeshRecords records;
    private int refused;
    private long refusedTotal;
    private int refusedSinceWarning;
    private int refusedQuadsMax;
    private long lastWarning = System.nanoTime() - WARNING_PERIOD_NANOS;
    private boolean hasAnnouncedPressure;

    private GeometryArena(Gpu gpu, Buffer quads, @Nullable SparseBuffer sparseQuads, @Nullable ArenaPages pages,
            long bytes, ArenaAllocator allocator, MeshRecords records, ArenaUploader uploader) {
        this.gpu = gpu;
        this.quads = quads;
        this.sparseQuads = sparseQuads;
        this.pages = pages;
        this.bytes = bytes;
        this.targetBytes = bytes;
        this.allocator = allocator;
        this.records = records;
        this.uploader = uploader;
        quadTexels = gpu.texelView(quads, QUAD_FORMAT);
    }

    public static @Nullable GeometryArena create(Gpu gpu, BackendSupport support, long bytes,
            @Nullable Sparse sparse) {
        gpu.assertRenderThread();

        if (!support.isAccepted()) {
            return null;
        }

        int segmentCount = ArenaSizing.segmentCount(bytes);
        ArenaAllocator allocator = new ArenaAllocator(segmentCount);
        MeshRecords records = MeshRecords.create(gpu, segmentCount);
        if (sparse == null) {
            Buffer quads = gpu.buffer(LABEL, USAGE, bytes);
            Eminus.LOGGER.info("Geometry arena of {} MiB: {} segments of {} quads",
                    bytes >> MIB_SHIFT, segmentCount, ArenaAllocator.QUADS_PER_SEGMENT);
            return new GeometryArena(gpu, quads, null, null, bytes, allocator, records, ArenaUploader.create(gpu));
        }

        SparseBuffer quads = sparse.reserve(LABEL, USAGE, bytes);
        ArenaPages pages = new ArenaPages(segmentCount, ArenaSizing.segmentsPerPage(sparse.getPageBytes()));
        Eminus.LOGGER.info("Geometry arena reserved {} MiB as a sparse buffer: {} segments of {} quads in {} pages"
                        + " of {} KiB, 0 MiB committed", bytes >> MIB_SHIFT, segmentCount, ArenaAllocator.QUADS_PER_SEGMENT,
                pages.getPageCount(), sparse.getPageBytes() >> KIB_SHIFT);
        return new GeometryArena(gpu, quads, quads, pages, bytes, allocator, records, ArenaUploader.create(gpu));
    }

    public TexelView getQuadTexels() {
        return quadTexels;
    }

    public MeshRecords getRecords() {
        return records;
    }

    public int getMeshCount() {
        return held.size();
    }

    public int getUsedSegmentCount() {
        return allocator.getUsedSegmentCount();
    }

    public ArenaState state() {
        return new ArenaState(bytes, committedBytes(), pages == null ? PLAIN : pageBytes(pages, 1),
                allocator.getSegmentCount(), held.size(), allocator.getUsedSegmentCount(),
                allocator.getFreeSegmentCount(), allocator.largestFreeRunSegments(), allocator.getFreeRunCount(), refusedTotal, isUnderPressure());
    }

    public long getTargetBytes() {
        return targetBytes;
    }

    public long committedBytes() {
        return pages == null ? bytes : pageBytes(pages, pages.getCommittedPageCount());
    }

    public boolean isUnderPressure() {
        return pressure.isHolding();
    }

    public boolean isPastLowWater() {
        return pressure.isPastLowWater();
    }

    @Override
    public @Nullable MeshSlot getSlot(long key) {
        return held.get(key);
    }

    public int accept(List<CellMesh> meshes, int from, Refusals refusals) {
        gpu.assertRenderThread();
        refused = 0;
        int index = upload(meshes, from, refusals);
        if (refused > 0) {
            warnAboutRefusals();
        }

        decommitEmptied();
        compactIfFits();
        updatePressure();
        return index;
    }

    private int upload(List<CellMesh> meshes, int from, Refusals refusals) {
        int index = from;

        try (ArenaUploader.Step step = uploader.step()) {
            while (index < meshes.size()) {
                CellMesh mesh = meshes.get(index);
                if (mesh.isEmpty()) {
                    release(mesh.key());
                    index++;
                    continue;
                }

                Staging.Staged staged = step.stage(mesh);
                if (staged == null) {
                    break;
                }

                MeshSlot placed = place(mesh);
                if (placed == null) {
                    refuse(mesh.getQuadCount());
                    refusals.refused(mesh.key(), held.containsKey(mesh.key()));
                } else {
                    step.copy(staged, quads, placed.segment() * ArenaSizing.SEGMENT_BYTES);
                }

                index++;
            }
        }

        return index;
    }

    private void updatePressure() {
        if (pressure.tryUpdate(allocator.getUsedSegmentCount(), ArenaSizing.segmentCount(targetBytes), refused > 0)
                && !hasAnnouncedPressure) {
            hasAnnouncedPressure = true;
            Eminus.LOGGER.info("Geometry arena of {} MiB is full: the far layer stops refining and is drawn coarser"
                    + " than the detail distance asks", targetBytes >> MIB_SHIFT);
        }
    }

    public void resize(long wanted) {
        gpu.assertRenderThread();
        if (pages != null || wanted == targetBytes) {
            return;
        }

        targetBytes = wanted;
        if (wanted > bytes) {
            grow(wanted);
        } else if (wanted < bytes) {
            Eminus.LOGGER.info("Geometry arena of {} MiB shrinks to {} MiB once its meshes fit", bytes >> MIB_SHIFT,
                    wanted >> MIB_SHIFT);
            compactIfFits();
        }
    }

    private void grow(long wanted) {
        int segmentCount = ArenaSizing.segmentCount(wanted);
        Buffer grown = gpu.buffer(LABEL, USAGE, wanted);
        gpu.copy(quads, 0, grown, 0, bytes);
        Eminus.LOGGER.info("Geometry arena grew in place from {} to {} MiB: {} segments of {} quads",
                bytes >> MIB_SHIFT, wanted >> MIB_SHIFT, segmentCount, ArenaAllocator.QUADS_PER_SEGMENT);
        replaceQuads(grown, wanted);
        allocator.grow(segmentCount);
        records = records.grown(segmentCount);
    }

    private void compactIfFits() {
        int segmentCount = ArenaSizing.segmentCount(targetBytes);
        if (targetBytes >= bytes || allocator.getUsedSegmentCount() > segmentCount) {
            return;
        }

        Buffer packed = gpu.buffer(LABEL, USAGE, targetBytes);
        ArenaAllocator packing = new ArenaAllocator(segmentCount);
        MeshRecords packedRecords = MeshRecords.create(gpu, segmentCount);
        MeshSlot[] slots = held.values().toArray(MeshSlot[]::new);
        Arrays.sort(slots, Comparator.comparingInt(MeshSlot::segment));
        int runFrom = 0;
        int runTo = 0;
        int runTarget = 0;
        for (MeshSlot slot : slots) {
            int lengthSegments = ArenaAllocator.segmentsFor(slot.getSlotCount());
            int segment = packing.allocate(slot.getSlotCount());
            if (slot.segment() != runTo || segment != runTarget + runTo - runFrom) {
                copySegments(packed, runFrom, runTarget, runTo - runFrom);
                runFrom = slot.segment();
                runTarget = segment;
            }
            runTo = slot.segment() + lengthSegments;
            MeshSlot moved = slot.at(segment);
            held.put(slot.key(), moved);
            packedRecords.write(moved);
        }
        copySegments(packed, runFrom, runTarget, runTo - runFrom);

        Eminus.LOGGER.info("Geometry arena compacted from {} to {} MiB: {} meshes in {} segments",
                bytes >> MIB_SHIFT, targetBytes >> MIB_SHIFT, slots.length, packing.getUsedSegmentCount());
        replaceQuads(packed, targetBytes);
        allocator = packing;
        records.close();
        records = packedRecords;
    }

    private void copySegments(Buffer target, int from, int to, int lengthSegments) {
        if (lengthSegments > 0) {
            gpu.copy(quads, from * ArenaSizing.SEGMENT_BYTES, target, to * ArenaSizing.SEGMENT_BYTES,
                    lengthSegments * ArenaSizing.SEGMENT_BYTES);
        }
    }

    private void replaceQuads(Buffer replacement, long replacementBytes) {
        quadTexels.close();
        quads.close();
        quads = replacement;
        bytes = replacementBytes;
        quadTexels = gpu.texelView(quads, QUAD_FORMAT);
    }

    public void evict(LongCollection keys) {
        gpu.assertRenderThread();

        for (LongIterator key = keys.iterator(); key.hasNext(); ) {
            release(key.nextLong());
        }
    }

    private @Nullable MeshSlot place(CellMesh mesh) {
        MeshSlot previous = held.get(mesh.key());
        int segment = previous == null
                ? allocator.allocate(mesh.getSlotCount())
                : allocator.replace(previous.segment(), previous.getSlotCount(), mesh.getSlotCount());
        if (segment == ArenaAllocator.NO_SEGMENT) {
            return null;
        }

        if (previous != null) {
            unpage(previous);
        }

        MeshSlot placed = MeshSlot.of(mesh, segment);
        ArenaPages paged = pages;
        SparseBuffer sparse = sparseQuads;
        if (paged != null && sparse != null) {
            paged.place(segment, ArenaAllocator.segmentsFor(mesh.getSlotCount()),
                    (first, count) -> sparse.commit(pageBytes(paged, first), pageBytes(paged, count)));
        }
        held.put(mesh.key(), placed);
        records.write(placed);

        return placed;
    }

    private void refuse(int quads) {
        refused++;
        refusedTotal++;
        refusedSinceWarning++;
        refusedQuadsMax = Math.max(refusedQuadsMax, quads);
    }

    private void warnAboutRefusals() {
        long now = System.nanoTime();
        if (now - lastWarning < WARNING_PERIOD_NANOS) {
            return;
        }

        lastWarning = now;
        Eminus.LOGGER.warn("{} cells of up to {} quads do not fit the arena and wait for its pressure to lift: {} free"
                        + " segments, largest free run {} segments, {} free runs",
                refusedSinceWarning, refusedQuadsMax, allocator.getFreeSegmentCount(), allocator.largestFreeRunSegments(),
                allocator.getFreeRunCount());
        refusedSinceWarning = 0;
        refusedQuadsMax = 0;
    }

    private void release(long key) {
        MeshSlot released = held.remove(key);
        if (released == null) {
            return;
        }

        allocator.free(released.segment(), released.getSlotCount());
        unpage(released);
    }

    private void unpage(MeshSlot released) {
        if (pages != null) {
            pages.free(released.segment(), ArenaAllocator.segmentsFor(released.getSlotCount()));
        }
    }

    private void decommitEmptied() {
        ArenaPages paged = pages;
        SparseBuffer sparse = sparseQuads;
        if (paged != null && sparse != null) {
            paged.drainEmptied(
                    (first, count) -> sparse.decommit(pageBytes(paged, first), pageBytes(paged, count)));
        }
    }

    private static long pageBytes(ArenaPages pages, int count) {
        return (long) count * pages.getSegmentsPerPage() * ArenaSizing.SEGMENT_BYTES;
    }

    @FunctionalInterface
    public interface Refusals {
        void refused(long key, boolean isKept);
    }

    @Override
    public void close() {
        uploader.close();
        records.close();
        quadTexels.close();
        quads.close();
    }
}
