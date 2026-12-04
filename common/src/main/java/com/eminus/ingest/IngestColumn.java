package com.eminus.ingest;

import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;

import org.jspecify.annotations.Nullable;

public interface IngestColumn {
    int getChunkX();

    int getChunkZ();

    int getSectionCount();

    int getSectionY(int index);

    boolean shouldSubmit(int index);

    boolean hasBlocks();

    LevelChunkSection getSection(int index);

    BiomeWindow captureBiomeWindow(int index);

    DataLayer getSkyLight(int index);

    @Nullable DataLayer getBlockLight(int index);
}
