package com.eminus.ingest.saved;

import java.util.Objects;

import com.eminus.ingest.BiomeWindow;
import com.eminus.ingest.ColumnLight;
import com.eminus.ingest.IngestColumn;
import com.eminus.ingest.SectionConverter;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;

import org.jspecify.annotations.Nullable;

public final class SavedColumn implements IngestColumn {
    public static final int NEIGHBOR_REACH_SECTIONS = 1;
    public static final int NEIGHBOR_SIDE_SECTIONS = 2 * NEIGHBOR_REACH_SECTIONS + 1;

    private static final String SUBMITTED = "submits answers false for a section the save lacks";

    private final SavedChunk center;
    private final @Nullable SavedChunk[] around;
    private final boolean hasSky;
    private final long biomeZoomSeed;

    public SavedColumn(SavedChunk center, @Nullable SavedChunk[] around, boolean hasSky, long biomeZoomSeed) {
        this.center = center;
        this.around = around;
        this.hasSky = hasSky;
        this.biomeZoomSeed = biomeZoomSeed;
    }

    public enum Verdict {
        ACCEPTED,
        NOT_SAVED,
        NOT_FULL,
        UNLIT,
        NO_NEIGHBORS
    }

    public static int neighborIndex(int dx, int dz) {
        return (dz + NEIGHBOR_REACH_SECTIONS) * NEIGHBOR_SIDE_SECTIONS + dx + NEIGHBOR_REACH_SECTIONS;
    }

    public static Verdict judge(@Nullable SavedChunk[] around) {
        SavedChunk center = around[neighborIndex(0, 0)];
        if (center == null) {
            return Verdict.NOT_SAVED;
        }

        if (!center.isFull()) {
            return Verdict.NOT_FULL;
        }

        if (!center.isLit()) {
            return Verdict.UNLIT;
        }

        for (SavedChunk neighbor : around) {
            if (neighbor == null || !neighbor.hasBiomes()) {
                return Verdict.NO_NEIGHBORS;
            }
        }

        return Verdict.ACCEPTED;
    }

    @Override
    public int getChunkX() {
        return center.getChunkX();
    }

    @Override
    public int getChunkZ() {
        return center.getChunkZ();
    }

    @Override
    public int getSectionCount() {
        return center.getSectionCount();
    }

    @Override
    public int getSectionY(int index) {
        return center.getMinSectionY() + index;
    }

    @Override
    public boolean shouldSubmit(int index) {
        LevelChunkSection section = center.getSection(index);
        if (section == null) {
            return false;
        }

        return !section.hasOnlyAir() || SectionConverter.isLightDifferentFromBlank(sky(index), getBlockLight(index));
    }

    @Override
    public boolean hasBlocks() {
        for (int index = 0; index < getSectionCount(); index++) {
            if (center.hasBlocks(getSectionY(index))) {
                return true;
            }
        }

        return false;
    }

    @Override
    public LevelChunkSection getSection(int index) {
        return Objects.requireNonNull(center.getSection(index), SUBMITTED);
    }

    @Override
    @SuppressWarnings("NullAway")
    public BiomeWindow captureBiomeWindow(int index) {
        return BiomeWindow.captureSaved(center.getBiomes(index), this::noiseBiome, getChunkX(), getSectionY(index),
                getChunkZ(), biomeZoomSeed);
    }

    @Override
    public DataLayer getSkyLight(int index) {
        return Objects.requireNonNullElseGet(sky(index), () -> ColumnLight.openSky(hasSky));
    }

    @Override
    public @Nullable DataLayer getBlockLight(int index) {
        return center.layer(LightLayer.BLOCK, getSectionY(index));
    }

    private @Nullable DataLayer sky(int index) {
        return ColumnLight.sky(this::engineLayer, hasSky, getSectionY(index), center.maxLightSection());
    }

    private @Nullable DataLayer engineLayer(LightLayer layer, int sectionY) {
        DataLayer stored = center.layer(layer, sectionY);
        if (stored != null || layer != LightLayer.SKY || !hasSky || !hasEngineHeldLayer(sectionY)) {
            return stored;
        }

        return new DataLayer();
    }

    private boolean hasEngineHeldLayer(int sectionY) {
        for (SavedChunk chunk : around) {
            for (int dy = -NEIGHBOR_REACH_SECTIONS; dy <= NEIGHBOR_REACH_SECTIONS; dy++) {
                if (chunk != null && chunk.hasBlocks(sectionY + dy)) {
                    return true;
                }
            }
        }

        return false;
    }

    private @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        SavedChunk neighbor = around[neighborIndex(QuartPos.toSection(quartX) - getChunkX(),
                QuartPos.toSection(quartZ) - getChunkZ())];
        return neighbor == null ? null : neighbor.noiseBiome(quartX, quartY, quartZ);
    }
}
