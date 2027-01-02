package com.eminus.ingest;

import java.util.BitSet;
import java.util.Collection;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.eminus.Eminus;
import com.eminus.cell.ColumnCoverage;
import com.eminus.cell.state.Dictionary;
import com.eminus.cell.state.StateTable;
import com.eminus.ingest.merge.CellChangeListener;
import com.eminus.ingest.merge.CellMerger;
import com.eminus.ingest.merge.NeighborSections;
import com.eminus.ingest.pyramid.PyramidDownsampler;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.mixin.accessor.BiomeManagerAccessor;
import com.eminus.work.WorkService;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import org.jspecify.annotations.Nullable;

public final class IngestService {
    private static final int NEIGHBOR_REACH_CHUNKS = 1;
    private static final int NEIGHBOR_SIDE_CHUNKS = 2 * NEIGHBOR_REACH_CHUNKS + 1;
    private static final int SECTION_BLOCKS = 16 * 16 * 16;
    private static final int SMALLEST_INDEX_BITS = 4;
    private static final int SMALLEST_INDEX_ARRAY_BYTES = SECTION_BLOCKS * SMALLEST_INDEX_BITS / Long.SIZE * Long.BYTES;

    private final WorkService<SectionPyramid> service;
    private final StateTable states;
    private final Dictionary<String> biomes;
    private final CellMerger merger;
    private final ColumnCoverage coverage;
    private final CellChangeListener listener;
    private final SectionDebounce debounce = new SectionDebounce(SectionDebounce.WINDOW_MILLIS);
    private final LongOpenHashSet deferred = new LongOpenHashSet();
    private final LongOpenHashSet lightOnly = new LongOpenHashSet();
    private final LightDigests digests = new LightDigests();
    private final Queue<Long> stale = new ConcurrentLinkedQueue<>();
    private final Queue<Long> imported = new ConcurrentLinkedQueue<>();
    private final Object flight = new Object();

    private volatile boolean isRunning = true;
    private int inFlight;

    public IngestService(WorkService<SectionPyramid> service, StateTable states, Dictionary<String> biomes,
            CellMerger merger, ColumnCoverage coverage, CellChangeListener listener) {
        this.service = service;
        this.states = states;
        this.biomes = biomes;
        this.merger = merger;
        this.coverage = coverage;
        this.listener = listener;
    }

    public int getQueuedCount() {
        return service.pending();
    }

    public int getPendingBlockChangeCount() {
        return debounce.getSize();
    }

    public void submitChunk(LevelChunk chunk, IngestTrigger trigger) {
        ChunkPos chunkPos = chunk.getPos();
        if (trigger == IngestTrigger.UNLOAD) {
            flushMarked(chunk);
        }

        retryDeferred(chunk.getLevel(), chunkPos.x, chunkPos.z);
        ingestChunk(chunk, trigger);
        if (trigger == IngestTrigger.UNLOAD) {
            digests.forgetColumn(chunkPos.x, chunkPos.z, chunk.getMinSection(), chunk.getMaxSection() - 1);
        }
    }

    public void submitBiomeChange(Level level, Collection<ChunkPos> changed) {
        LongOpenHashSet reached = new LongOpenHashSet();
        for (ChunkPos pos : changed) {
            for (int dz = -NEIGHBOR_REACH_CHUNKS; dz <= NEIGHBOR_REACH_CHUNKS; dz++) {
                for (int dx = -NEIGHBOR_REACH_CHUNKS; dx <= NEIGHBOR_REACH_CHUNKS; dx++) {
                    int chunkX = pos.x + dx;
                    int chunkZ = pos.z + dz;
                    LevelChunk chunk = reached.add(column(chunkX, chunkZ))
                            ? level.getChunkSource().getChunkNow(chunkX, chunkZ) : null;
                    if (chunk != null) {
                        submitChunk(chunk, IngestTrigger.BIOME);
                    }
                }
            }
        }
    }

    private void flushMarked(LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        boolean isCovered = coverage.isCovering(chunkPos.x, chunkPos.z);
        debounce.takeColumn(chunkPos.x, chunkPos.z, sectionNode -> {
            IngestTrigger trigger = markedTrigger(sectionNode);
            if (isCovered) {
                submitMarked(chunk, sectionNode, trigger);
            }
        });
    }

    private void retryDeferred(Level level, int chunkX, int chunkZ) {
        for (int dz = -NEIGHBOR_REACH_CHUNKS; dz <= NEIGHBOR_REACH_CHUNKS; dz++) {
            for (int dx = -NEIGHBOR_REACH_CHUNKS; dx <= NEIGHBOR_REACH_CHUNKS; dx++) {
                if ((dx != 0 || dz != 0) && deferred.remove(column(chunkX + dx, chunkZ + dz))) {
                    LevelChunk waiting = level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz);
                    if (waiting != null) {
                        ingestChunk(waiting, IngestTrigger.NEIGHBOR);
                    }
                }
            }
        }
    }

    private void ingestChunk(LevelChunk chunk, IngestTrigger trigger) {
        LiveColumn column = new LiveColumn(chunk);
        if (!tryAdmit(chunk, column)) {
            return;
        }

        boolean[] submitted = pickSections(column);
        if (trigger != IngestTrigger.UNLOAD && coverage.isHolding(column.getChunkX(), column.getChunkZ())) {
            probeSkippedSections(chunk, submitted);
        }

        ingestSections(column, submitted, trigger);
    }

    public void ingestSections(IngestColumn column, boolean[] submitted, IngestTrigger trigger) {
        int chunkX = column.getChunkX();
        int chunkZ = column.getChunkZ();
        int count = 0;
        for (boolean isPicked : submitted) {
            if (isPicked) {
                count++;
            }
        }

        if (count == 0) {
            service.enqueue(pyramid -> whileRunning(() -> cover(chunkX, chunkZ)));
            return;
        }

        WholeChunkIngest whole = new WholeChunkIngest(count);
        for (int index = 0; index < submitted.length; index++) {
            if (submitted[index]) {
                submit(column, index, whole, trigger);
            }
        }
    }

    private boolean tryAdmit(LevelChunk chunk, LiveColumn column) {
        ChunkPos chunkPos = chunk.getPos();
        if (ChunkRefusals.isRefusing(chunk.getLevel(), chunkPos.x, chunkPos.z)) {
            return false;
        }

        if (!column.isLightOn()) {
            Eminus.LOGGER.debug("Chunk {} has no light applied yet; it waits for its light trigger.", chunkPos);
            return false;
        }

        if (isAwaitingLightData(column, column.hasLightData())) {
            Eminus.LOGGER.debug("Chunk {} holds blocks and carries no light data; it is skipped.", chunkPos);
            return false;
        }

        if (!areNeighborsLoaded(chunk.getLevel(), chunkPos.x, chunkPos.z)) {
            deferred.add(column(chunkPos.x, chunkPos.z));
            return false;
        }

        return true;
    }

    public static boolean isAwaitingLightData(IngestColumn column, boolean hasLightData) {
        return !hasLightData && column.hasBlocks();
    }

    public static boolean[] pickSections(IngestColumn column) {
        boolean[] submitted = new boolean[column.getSectionCount()];
        for (int index = 0; index < submitted.length; index++) {
            submitted[index] = column.shouldSubmit(index);
        }

        return submitted;
    }

    private void probeSkippedSections(LevelChunk chunk, boolean[] submitted) {
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            if (!submitted[index] && sections[index].hasOnlyAir()) {
                probeSkipped(chunk.getPos().x, chunk.getSectionYFromSectionIndex(index), chunk.getPos().z);
            }
        }
    }

    private void probeSkipped(int sectionX, int sectionY, int sectionZ) {
        service.enqueue(pyramid -> whileRunning(() -> {
            if (merger.isStoringBeyondOpenSky(sectionX, sectionY, sectionZ)) {
                stale.add(SectionPos.asLong(sectionX, sectionY, sectionZ));
            }
        }));
    }

    private void requeueNeighbors(int sections, int sectionX, int sectionY, int sectionZ) {
        NeighborSections.forEach(sections, sectionX, sectionY, sectionZ,
                (x, y, z) -> stale.add(SectionPos.asLong(x, y, z)));
    }

    public void markBlockChange(BlockPos pos, long now) {
        markChanged(SectionPos.asLong(pos), now);
    }

    private void markChanged(long sectionNode, long now) {
        lightOnly.remove(sectionNode);
        debounce.mark(sectionNode, now);
    }

    public void markLightUpdate(SectionPos pos, long now) {
        if (!coverage.isCovering(pos.x(), pos.z())) {
            return;
        }

        long sectionNode = pos.asLong();
        if (!debounce.isHolding(sectionNode)) {
            lightOnly.add(sectionNode);
        }

        debounce.mark(sectionNode, now);
    }

    public void markLightPacket(int chunkX, int chunkZ, BitSet sections, int minSectionY, long now) {
        if (!coverage.isCovering(chunkX, chunkZ)) {
            return;
        }

        for (int index = sections.nextSetBit(0); index >= 0; index = sections.nextSetBit(index + 1)) {
            markLightUpdate(SectionPos.of(chunkX, minSectionY + index, chunkZ), now);
        }
    }

    public void pollDebounce(ClientLevel level, long now) {
        for (Long sectionNode = stale.poll(); sectionNode != null; sectionNode = stale.poll()) {
            markChanged(sectionNode, now);
        }

        for (Long column = imported.poll(); column != null; column = imported.poll()) {
            markHeldColumn(level, SectionPos.x(column), SectionPos.z(column), now);
        }

        debounce.drain(now, sectionNode -> submitMarked(level, sectionNode));
        deferred.removeIf(
                column -> level.getChunkSource().getChunkNow(SectionPos.x(column), SectionPos.z(column)) == null);
    }

    private void markHeldColumn(ClientLevel level, int chunkX, int chunkZ, long now) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) {
            return;
        }

        for (int index = 0; index < chunk.getSections().length; index++) {
            markChanged(SectionPos.asLong(chunkX, chunk.getSectionYFromSectionIndex(index), chunkZ), now);
        }
    }

    public void stop() {
        boolean isInterrupted = false;
        synchronized (flight) {
            isRunning = false;
            while (inFlight > 0) {
                try {
                    flight.wait();
                } catch (InterruptedException shutdown) {
                    isInterrupted = true;
                }
            }
        }

        if (isInterrupted) {
            Thread.currentThread().interrupt();
        }

        digests.clear();
        stale.clear();
        imported.clear();
    }

    private void whileRunning(Runnable work) {
        if (!tryEnter()) {
            return;
        }

        try {
            work.run();
        } finally {
            exit();
        }
    }

    private boolean tryEnter() {
        synchronized (flight) {
            if (isRunning) {
                inFlight++;
            }

            return isRunning;
        }
    }

    private void exit() {
        synchronized (flight) {
            inFlight--;
            if (inFlight == 0) {
                flight.notifyAll();
            }
        }
    }

    private void submitMarked(ClientLevel level, long sectionNode) {
        IngestTrigger trigger = markedTrigger(sectionNode);
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.x(sectionNode), SectionPos.z(sectionNode));
        if (chunk != null) {
            submitMarked(chunk, sectionNode, trigger);
        }
    }

    private IngestTrigger markedTrigger(long sectionNode) {
        return lightOnly.remove(sectionNode) ? IngestTrigger.LIGHT : IngestTrigger.BLOCK;
    }

    private void submitMarked(LevelChunk chunk, long sectionNode, IngestTrigger trigger) {
        int sectionX = SectionPos.x(sectionNode);
        int sectionZ = SectionPos.z(sectionNode);
        int index = chunk.getSectionIndexFromSectionY(SectionPos.y(sectionNode));
        LiveColumn column = new LiveColumn(chunk);
        if (index < 0 || index >= chunk.getSections().length || !column.isLightOn()
                || ChunkRefusals.isRefusing(chunk.getLevel(), sectionX, sectionZ)) {
            return;
        }

        if (!coverage.isHolding(sectionX, sectionZ)) {
            submitChunk(chunk, trigger);
            return;
        }

        // The light engine drops the layers of an air-only section whose 26 neighbors are air-only too, for good.
        if (!column.getSection(index).hasOnlyAir() && !column.isSkyPublished(index)) {
            return;
        }

        submit(column, index, null, trigger);
        submitRunBelow(column, index);
    }

    private void submitRunBelow(LiveColumn column, int index) {
        if (!column.hasSky()) {
            return;
        }

        for (int below = index - 1; below >= 0; below--) {
            if (!column.getSection(below).hasOnlyAir() || column.skyLayer(below) != null) {
                return;
            }

            submit(column, below, null, IngestTrigger.LIGHT);
        }
    }

    private void submit(IngestColumn column, int index, @Nullable WholeChunkIngest whole, IngestTrigger trigger) {
        int sectionX = column.getChunkX();
        int sectionY = column.getSectionY(index);
        int sectionZ = column.getChunkZ();
        DataLayer skyLight = column.getSkyLight(index);
        DataLayer blockLight = column.getBlockLight(index);

        boolean isDiffering = digests.tryRecord(SectionPos.asLong(sectionX, sectionY, sectionZ), skyLight, blockLight);
        if (trigger == IngestTrigger.LIGHT && !isDiffering) {
            return;
        }

        BiomeWindow window = column.captureBiomeWindow(index);
        boolean isEveryLevel = !coverage.isCovering(sectionX, sectionZ);
        PalettedContainer<BlockState> blocks = snapshot(column.getSection(index).getStates());

        service.enqueue(pyramid -> whileRunning(() -> {
            boolean isMerged = false;
            try {
                SectionConverter.convert(blocks, window, skyLight, blockLight, states, biomes, pyramid);

                PyramidDownsampler.build(pyramid, states, states);
                int requeued = isEveryLevel
                        ? merger.mergeEveryLevel(pyramid, sectionX, sectionY, sectionZ)
                        : merger.merge(pyramid, sectionX, sectionY, sectionZ);
                requeueNeighbors(requeued, sectionX, sectionY, sectionZ);

                isMerged = true;
            } finally {
                if (whole != null && whole.tryFinishSection(isMerged)) {
                    cover(sectionX, sectionZ);
                }
            }
        }));
    }

    private static PalettedContainer<BlockState> snapshot(PalettedContainer<BlockState> live) {
        return live.getSerializedSize() < SMALLEST_INDEX_ARRAY_BYTES ? live.recreate() : live.copy();
    }

    public boolean tryIngestColumn(IngestColumn column, SectionPyramid pyramid) {
        if (!tryEnter()) {
            return false;
        }

        try {
            return tryMergeColumn(column, pyramid);
        } finally {
            exit();
        }
    }

    private boolean tryMergeColumn(IngestColumn column, SectionPyramid pyramid) {
        if (coverage.isCovering(column.getChunkX(), column.getChunkZ())) {
            return false;
        }

        for (int index = 0; index < column.getSectionCount(); index++) {
            if (!isRunning) {
                return false;
            }

            if (column.shouldSubmit(index)) {
                SectionConverter.convert(column.getSection(index).getStates(), column.captureBiomeWindow(index),
                        column.getSkyLight(index), column.getBlockLight(index), states, biomes, pyramid);
                PyramidDownsampler.build(pyramid, states, states);
                int sectionY = column.getSectionY(index);
                requeueNeighbors(merger.mergeEveryLevel(pyramid, column.getChunkX(), sectionY, column.getChunkZ()),
                        column.getChunkX(), sectionY, column.getChunkZ());
            }
        }

        cover(column.getChunkX(), column.getChunkZ());
        imported.add(column(column.getChunkX(), column.getChunkZ()));
        return true;
    }

    private void cover(int chunkX, int chunkZ) {
        if (coverage.tryCover(chunkX, chunkZ)) {
            try {
                coverage.persist(chunkX, chunkZ);
            } catch (RuntimeException failure) {
                Eminus.LOGGER.error("Could not store column {}, {} as covered; it is ingested again after a restart.",
                        chunkX, chunkZ, failure);
            }

            listener.covered(chunkX, chunkZ);
        }
    }

    @SuppressWarnings("NullAway")
    static BiomeWindow biomeWindow(LevelChunk chunk, int sectionY) {
        Level level = chunk.getLevel();
        ChunkPos pos = chunk.getPos();
        LevelChunk[] around = new LevelChunk[NEIGHBOR_SIDE_CHUNKS * NEIGHBOR_SIDE_CHUNKS];
        for (int dz = -NEIGHBOR_REACH_CHUNKS; dz <= NEIGHBOR_REACH_CHUNKS; dz++) {
            for (int dx = -NEIGHBOR_REACH_CHUNKS; dx <= NEIGHBOR_REACH_CHUNKS; dx++) {
                around[neighborIndex(dx, dz)] = dx == 0 && dz == 0
                        ? chunk
                        : level.getChunkSource().getChunkNow(pos.x + dx, pos.z + dz);
            }
        }

        long seed = ((BiomeManagerAccessor) level.getBiomeManager()).eminus$biomeZoomSeed();
        return BiomeWindow.capture((quartX, quartY, quartZ) -> noiseBiome(pos, around, quartX, quartY, quartZ),
                pos.x, sectionY, pos.z, seed);
    }

    private static @Nullable Holder<Biome> noiseBiome(ChunkPos pos, LevelChunk[] around, int quartX, int quartY,
            int quartZ) {
        LevelChunk neighbor = around[neighborIndex(QuartPos.toSection(quartX) - pos.x,
                QuartPos.toSection(quartZ) - pos.z)];
        return neighbor == null ? null : neighbor.getNoiseBiome(quartX, quartY, quartZ);
    }

    private static boolean areNeighborsLoaded(Level level, int chunkX, int chunkZ) {
        for (int dz = -NEIGHBOR_REACH_CHUNKS; dz <= NEIGHBOR_REACH_CHUNKS; dz++) {
            for (int dx = -NEIGHBOR_REACH_CHUNKS; dx <= NEIGHBOR_REACH_CHUNKS; dx++) {
                if (level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz) == null) {
                    return false;
                }
            }
        }

        return true;
    }

    private static long column(int chunkX, int chunkZ) {
        return SectionPos.getZeroNode(chunkX, chunkZ);
    }

    private static int neighborIndex(int dx, int dz) {
        return (dz + NEIGHBOR_REACH_CHUNKS) * NEIGHBOR_SIDE_CHUNKS + dx + NEIGHBOR_REACH_CHUNKS;
    }

}
