package com.eminus.ingest.saved;

import com.eminus.ingest.BiomeWindow;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.biome.NoiseBiomeChunk;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.RetroGen;

import org.jspecify.annotations.Nullable;

public final class SavedBiomes {
    private final int chunkX;
    private final int chunkZ;
    private final int minSectionY;
    private final @Nullable PalettedContainerRO<Holder<Biome>>[] biomes;
    private final @Nullable NoiseBiomeChunk noiseGrid;
    private final @Nullable PalettedContainerFactory rerunFactory;

    SavedBiomes(int chunkX, int chunkZ, int minSectionY, @Nullable LevelChunkSection[] sections) {
        this(chunkX, chunkZ, minSectionY, sections, null, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    SavedBiomes(int chunkX, int chunkZ, int minSectionY, @Nullable LevelChunkSection[] sections,
            @Nullable NoiseBiomeChunk noiseGrid, @Nullable PalettedContainerFactory rerunFactory) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minSectionY = minSectionY;
        this.biomes = new PalettedContainerRO[sections.length];
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            biomes[index] = section == null ? null : section.getBiomes();
        }

        this.noiseGrid = noiseGrid;
        this.rerunFactory = rerunFactory;
    }

    static SavedBiomes of(SerializableChunkData data, @Nullable LevelChunkSection[] sections) {
        PalettedContainerFactory rerunFactory = isAwaitingBiomes(data.chunkStatus(), data.retroGen())
                ? data.containerFactory()
                : null;
        return new SavedBiomes(data.chunkPos().x(), data.chunkPos().z(), data.minSectionY(), sections,
                data.noiseBiomeChunk(), rerunFactory);
    }

    static boolean isFull(SerializableChunkData data) {
        return data.chunkStatus().isOrAfter(ChunkStatus.FULL)
                || isAwaitingBiomes(data.chunkStatus(), data.retroGen());
    }

    static boolean hasBiomes(SerializableChunkData data) {
        return data.chunkStatus().isOrAfter(ChunkStatus.NOISE_BIOMES);
    }

    static boolean isAwaitingBiomes(ChunkStatus status, @Nullable RetroGen retroGen) {
        return status.equals(ChunkStatus.NOISE_BIOMES) && retroGen != null
                && retroGen.getNextStatus(ChunkStatus.BIOMES).equals(ChunkStatus.FULL);
    }

    public @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        if (noiseGrid != null) {
            return noiseGrid.getNoiseBiome(quartX, quartY, quartZ);
        }

        int minY = SectionPos.sectionToBlockCoord(minSectionY);
        int maxY = minY + SectionPos.sectionToBlockCoord(biomes.length) - 1;
        int clampedY = Math.clamp(QuartPos.toBlock(quartY), minY, maxY);
        PalettedContainerRO<Holder<Biome>> section = biomes[SectionPos.blockToSectionCoord(clampedY) - minSectionY];
        return section == null ? null : section.get(SectionPos.sectionRelative(QuartPos.toBlock(quartX)),
                SectionPos.sectionRelative(clampedY), SectionPos.sectionRelative(QuartPos.toBlock(quartZ)));
    }

    public BiomeWindow captureWindow(int index, NoiseBiomeResolver source, long seed) {
        PalettedContainerRO<Holder<Biome>> stored = biomes[index];
        if (stored == null || rerunFactory == null) {
            return BiomeWindow.captureSaved(stored);
        }

        return BiomeWindow.captureSaved(rerunBiomes(stored, minSectionY + index, source, seed, rerunFactory));
    }

    private PalettedContainerRO<Holder<Biome>> rerunBiomes(PalettedContainerRO<Holder<Biome>> stored, int sectionY,
            NoiseBiomeResolver source, long seed, PalettedContainerFactory factory) {
        int minY = SectionPos.sectionToBlockCoord(sectionY);
        ProtoChunk section = new ProtoChunk(new ChunkPos(chunkX, chunkZ), UpgradeData.EMPTY,
                LevelHeightAccessor.create(minY, SectionPos.SECTION_SIZE), factory, null);
        return new CachedChunkBiomeResolver(section, source, seed).fillSection(stored,
                SectionPos.sectionToBlockCoord(chunkX), minY, SectionPos.sectionToBlockCoord(chunkZ));
    }
}
