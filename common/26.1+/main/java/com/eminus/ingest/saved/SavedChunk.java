package com.eminus.ingest.saved;

import java.util.BitSet;

import com.eminus.ingest.BiomeWindow;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

import org.jspecify.annotations.Nullable;

public final class SavedChunk {
    private static final int LIGHT_SECTIONS_BELOW = 1;
    private static final int LIGHT_SECTIONS_BEYOND = 2;
    private static final int QUART_IN_SECTION_MASK = BiomeWindow.QUARTS_PER_SECTION - 1;

    private final int chunkX;
    private final int chunkZ;
    private final int minSectionY;
    private final @Nullable LevelChunkSection[] sections;
    private final @Nullable DataLayer[] skyLight;
    private final @Nullable DataLayer[] blockLight;
    private final @Nullable PalettedContainerRO<Holder<Biome>>[] biomes;
    private final BitSet occupied;
    private final boolean isFull;
    private final boolean hasBiomes;
    private final boolean isLit;
    private final boolean isUpgraded;

    public SavedChunk(int chunkX, int chunkZ, int minSectionY, @Nullable LevelChunkSection[] sections,
            @Nullable DataLayer[] skyLight, @Nullable DataLayer[] blockLight, boolean isFull, boolean hasBiomes,
            boolean isLit, boolean isUpgraded) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minSectionY = minSectionY;
        this.sections = sections;
        this.skyLight = skyLight;
        this.blockLight = blockLight;
        this.biomes = biomesOf(sections);
        this.occupied = new BitSet(sections.length);
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            occupied.set(index, section != null && !section.hasOnlyAir());
        }

        this.isFull = isFull;
        this.hasBiomes = hasBiomes;
        this.isLit = isLit;
        this.isUpgraded = isUpgraded;
    }

    private SavedChunk(SavedChunk whole) {
        this.chunkX = whole.chunkX;
        this.chunkZ = whole.chunkZ;
        this.minSectionY = whole.minSectionY;
        this.sections = new LevelChunkSection[whole.sections.length];
        this.skyLight = new DataLayer[0];
        this.blockLight = new DataLayer[0];
        this.biomes = whole.biomes;
        this.occupied = whole.occupied;
        this.isFull = false;
        this.hasBiomes = whole.hasBiomes;
        this.isLit = false;
        this.isUpgraded = whole.isUpgraded;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static @Nullable PalettedContainerRO<Holder<Biome>>[] biomesOf(@Nullable LevelChunkSection[] sections) {
        PalettedContainerRO<Holder<Biome>>[] biomes = new PalettedContainerRO[sections.length];
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            biomes[index] = section == null ? null : section.getBiomes();
        }

        return biomes;
    }

    public SavedChunk asNeighbor() {
        return new SavedChunk(this);
    }

    public static SavedChunk of(SerializableChunkData data, int sectionCount, boolean isUpgraded) {
        int minSectionY = data.minSectionY();
        LevelChunkSection[] sections = new LevelChunkSection[sectionCount];
        DataLayer[] skyLight = new DataLayer[sectionCount + LIGHT_SECTIONS_BEYOND];
        DataLayer[] blockLight = new DataLayer[sectionCount + LIGHT_SECTIONS_BEYOND];
        for (SerializableChunkData.SectionData saved : data.sectionData()) {
            int index = saved.y() - minSectionY;
            if (index >= 0 && index < sectionCount) {
                sections[index] = saved.chunkSection();
            }

            int lightIndex = index + LIGHT_SECTIONS_BELOW;
            if (lightIndex >= 0 && lightIndex < skyLight.length) {
                skyLight[lightIndex] = saved.skyLight();
                blockLight[lightIndex] = saved.blockLight();
            }
        }

        ChunkStatus status = data.chunkStatus();
        return new SavedChunk(data.chunkPos().x(), data.chunkPos().z(), minSectionY, sections, skyLight, blockLight,
                status.isOrAfter(ChunkStatus.FULL), status.isOrAfter(ChunkStatus.BIOMES), data.lightCorrect(),
                isUpgraded);
    }

    public int getChunkX() {
        return chunkX;
    }

    public int getChunkZ() {
        return chunkZ;
    }

    public int getMinSectionY() {
        return minSectionY;
    }

    public int getSectionCount() {
        return sections.length;
    }

    public int maxLightSection() {
        return minSectionY - LIGHT_SECTIONS_BELOW + skyLight.length;
    }

    public boolean isFull() {
        return isFull;
    }

    public boolean hasBiomes() {
        return hasBiomes;
    }

    public boolean isLit() {
        return isLit;
    }

    public boolean isUpgraded() {
        return isUpgraded;
    }

    public @Nullable LevelChunkSection getSection(int index) {
        return sections[index];
    }

    public @Nullable PalettedContainerRO<Holder<Biome>> getBiomes(int index) {
        return biomes[index];
    }

    public boolean hasBlocks(int sectionY) {
        int index = sectionY - minSectionY;
        if (index < 0 || index >= sections.length) {
            return false;
        }

        return occupied.get(index);
    }

    public @Nullable DataLayer layer(LightLayer layer, int sectionY) {
        int index = sectionY - minSectionY + LIGHT_SECTIONS_BELOW;
        if (index < 0 || index >= skyLight.length) {
            return null;
        }

        return layer == LightLayer.SKY ? skyLight[index] : blockLight[index];
    }

    public @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        int quartMinY = QuartPos.fromSection(minSectionY);
        int quartMaxY = quartMinY + QuartPos.fromSection(sections.length) - 1;
        int clampedQuartY = Math.clamp(quartY, quartMinY, quartMaxY);
        PalettedContainerRO<Holder<Biome>> section = biomes[QuartPos.toSection(clampedQuartY) - minSectionY];
        return section == null ? null : section.get(quartX & QUART_IN_SECTION_MASK,
                clampedQuartY & QUART_IN_SECTION_MASK, quartZ & QUART_IN_SECTION_MASK);
    }
}
