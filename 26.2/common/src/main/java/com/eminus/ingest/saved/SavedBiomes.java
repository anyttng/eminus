package com.eminus.ingest.saved;

import com.eminus.ingest.BiomeWindow;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

import org.jspecify.annotations.Nullable;

public final class SavedBiomes {
    private static final int QUART_IN_SECTION_MASK = BiomeWindow.QUARTS_PER_SECTION - 1;

    private final int chunkX;
    private final int chunkZ;
    private final int minSectionY;
    private final @Nullable PalettedContainerRO<Holder<Biome>>[] biomes;

    @SuppressWarnings({"unchecked", "rawtypes"})
    SavedBiomes(int chunkX, int chunkZ, int minSectionY, @Nullable LevelChunkSection[] sections) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minSectionY = minSectionY;
        this.biomes = new PalettedContainerRO[sections.length];
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            biomes[index] = section == null ? null : section.getBiomes();
        }
    }

    static SavedBiomes of(SerializableChunkData data, @Nullable LevelChunkSection[] sections) {
        return new SavedBiomes(data.chunkPos().x(), data.chunkPos().z(), data.minSectionY(), sections);
    }

    static boolean isFull(SerializableChunkData data) {
        return data.chunkStatus().isOrAfter(ChunkStatus.FULL);
    }

    static boolean hasBiomes(SerializableChunkData data) {
        return data.chunkStatus().isOrAfter(ChunkStatus.BIOMES);
    }

    public @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        int quartMinY = QuartPos.fromSection(minSectionY);
        int quartMaxY = quartMinY + QuartPos.fromSection(biomes.length) - 1;
        int clampedQuartY = Math.clamp(quartY, quartMinY, quartMaxY);
        PalettedContainerRO<Holder<Biome>> section = biomes[QuartPos.toSection(clampedQuartY) - minSectionY];
        return section == null ? null : section.get(quartX & QUART_IN_SECTION_MASK,
                clampedQuartY & QUART_IN_SECTION_MASK, quartZ & QUART_IN_SECTION_MASK);
    }

    public BiomeWindow captureWindow(int index, BiomeManager.NoiseBiomeSource source, long seed) {
        return BiomeWindow.captureSaved(biomes[index], source, chunkX, minSectionY + index, chunkZ, seed);
    }
}
