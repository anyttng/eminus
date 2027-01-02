package com.eminus.ingest.rig;

import com.eminus.ingest.IngestColumn;
import com.eminus.ingest.IngestService;
import com.eminus.ingest.IngestTrigger;
import com.eminus.ingest.saved.SavedChunk;
import com.eminus.ingest.saved.SavedColumn;

import net.minecraft.core.Holder;
import net.minecraft.util.CrudeIncrementalIntIdentityHashBiMap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

public final class IngestColumns {
    public static final int BOTTOM = 0;
    public static final int TOP = 2;

    private static final int SECTIONS = 3;
    private static final int LIGHT_SECTIONS = SECTIONS + 2;

    public static SavedChunk stoneChunk(int chunkX, int chunkZ, int minSectionY) {
        LevelChunkSection[] sections = new LevelChunkSection[SECTIONS];
        sections[BOTTOM] = section(Blocks.STONE.defaultBlockState());
        sections[TOP] = section(Blocks.STONE.defaultBlockState());
        return new SavedChunk(chunkX, chunkZ, minSectionY, sections, new DataLayer[LIGHT_SECTIONS],
                new DataLayer[LIGHT_SECTIONS], true, true, true, false);
    }

    public static SavedColumn stone(int chunkX, int chunkZ, int minSectionY, long biomeZoomSeed) {
        return alone(stoneChunk(chunkX, chunkZ, minSectionY), biomeZoomSeed);
    }

    public static SavedColumn air(int chunkX, int chunkZ, int minSectionY, long biomeZoomSeed) {
        LevelChunkSection[] sections = new LevelChunkSection[SECTIONS];
        for (int index = 0; index < SECTIONS; index++) {
            sections[index] = section(Blocks.AIR.defaultBlockState());
        }

        return alone(new SavedChunk(chunkX, chunkZ, minSectionY, sections, new DataLayer[LIGHT_SECTIONS],
                new DataLayer[LIGHT_SECTIONS], true, true, true, false), biomeZoomSeed);
    }

    public static void submit(IngestService ingest, IngestColumn column) {
        ingest.ingestSections(column, IngestService.pickSections(column), IngestTrigger.PACKET);
    }

    public static void submitWithoutLightData(IngestService ingest, IngestColumn column) {
        if (!IngestService.isAwaitingLightData(column, false)) {
            submit(ingest, column);
        }
    }

    private static SavedColumn alone(SavedChunk center, long biomeZoomSeed) {
        SavedChunk[] around = new SavedChunk[SavedColumn.NEIGHBOR_SIDE_SECTIONS * SavedColumn.NEIGHBOR_SIDE_SECTIONS];
        around[SavedColumn.neighborIndex(0, 0)] = center;
        return new SavedColumn(center, around, false, biomeZoomSeed);
    }

    private static LevelChunkSection section(BlockState state) {
        Holder<Biome> biome = Holder.direct(null);
        CrudeIncrementalIntIdentityHashBiMap<Holder<Biome>> biomeIds = CrudeIncrementalIntIdentityHashBiMap.create(1);
        biomeIds.add(biome);
        return new LevelChunkSection(
                new PalettedContainer<>(state, Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY)),
                new PalettedContainer<>(biome, Strategy.createForBiomes(biomeIds)));
    }

    private IngestColumns() {
    }
}
