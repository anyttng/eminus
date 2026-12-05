package com.eminus.ingest;

import java.util.Objects;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;

import org.jspecify.annotations.Nullable;

public final class LiveColumn implements IngestColumn {
    private final LevelChunk chunk;
    private final LevelLightEngine light;

    public LiveColumn(LevelChunk chunk) {
        this.chunk = chunk;
        this.light = chunk.getLevel().getLightEngine();
    }

    @Override
    public int getChunkX() {
        return ChunkPositions.chunkX(chunk.getPos());
    }

    @Override
    public int getChunkZ() {
        return ChunkPositions.chunkZ(chunk.getPos());
    }

    @Override
    public int getSectionCount() {
        return chunk.getSections().length;
    }

    @Override
    public int getSectionY(int index) {
        return chunk.getSectionYFromSectionIndex(index);
    }

    @Override
    public boolean shouldSubmit(int index) {
        if (!getSection(index).hasOnlyAir()) {
            return isSkyPublished(index);
        }

        return SectionConverter.isLightDifferentFromBlank(sky(index), getBlockLight(index));
    }

    @Override
    public boolean hasBlocks() {
        for (LevelChunkSection section : chunk.getSections()) {
            if (!section.hasOnlyAir()) {
                return true;
            }
        }

        return false;
    }

    @Override
    public LevelChunkSection getSection(int index) {
        return chunk.getSections()[index];
    }

    @Override
    public BiomeWindow captureBiomeWindow(int index) {
        return IngestService.biomeWindow(chunk, getSectionY(index));
    }

    @Override
    public DataLayer getSkyLight(int index) {
        return Objects.requireNonNullElseGet(sky(index), () -> ColumnLight.openSky(hasSky()));
    }

    @Override
    public @Nullable DataLayer getBlockLight(int index) {
        return layer(LightLayer.BLOCK, getSectionY(index));
    }

    public boolean isLightOn() {
        return LightEngineColumns.isLightOn(light, getChunkX(), getChunkZ());
    }

    public boolean hasLightData() {
        for (int index = 0; index < getSectionCount(); index++) {
            if (skyLayer(index) != null || getBlockLight(index) != null) {
                return true;
            }
        }

        return false;
    }

    public boolean hasSky() {
        return light.getLayerListener(LightLayer.SKY) != LayerLightEventListener.DummyLightLayerEventListener.INSTANCE;
    }

    public boolean isSkyPublished(int index) {
        return !hasSky() || skyLayer(index) != null;
    }

    public @Nullable DataLayer skyLayer(int index) {
        return layer(LightLayer.SKY, getSectionY(index));
    }

    private @Nullable DataLayer sky(int index) {
        return ColumnLight.sky(this::layer, hasSky(), getSectionY(index), light.getMaxLightSection());
    }

    private @Nullable DataLayer layer(LightLayer layer, int sectionY) {
        return light.getLayerListener(layer).getDataLayerData(SectionPos.of(getChunkX(), sectionY, getChunkZ()));
    }
}
