package com.eminus.cell.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.eminus.ingest.BiomeWindow;
import com.eminus.ingest.ChunkPositions;
import com.eminus.ingest.pyramid.SectionPyramid;
import com.eminus.ingest.saved.SavedChunk;
import com.eminus.ingest.saved.SavedColumn;
import com.eminus.ingest.saved.ServerSave;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import org.jspecify.annotations.Nullable;

public final class UpgradeBiomeReading {
    public static final int CHUNK_X = 0;
    public static final int CHUNK_Z = 1;
    public static final int STATUS = 2;
    public static final int INTERIOR_BLOCKS = 3;
    public static final int INTERIOR_MISMATCHES = 4;
    public static final int BAND_BLOCKS = 5;
    public static final int BAND_MISMATCHES = 6;
    public static final int FIRST_BLOCK_X = 7;
    public static final int FIRST_BLOCK_Y = 8;
    public static final int FIRST_BLOCK_Z = 9;
    public static final int FIRST_LIVE_BIOME = 10;
    public static final int FIRST_SAVED_BIOME = 11;
    public static final int FIELD_COUNT = 12;

    public static final long COMPARED = 0L;
    public static final long LIVE_NOT_LOADED = 1L;
    public static final long SAVED_REFUSED = 2L;
    public static final long NO_BIOME = -1L;

    private static final int SIDE_BLOCKS = SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final int BAND_WIDTH_BLOCKS = 2;

    public static List<long[]> compare(ServerLevel level, int minChunkX, int minChunkZ, int sideChunks,
            Map<Long, CompoundTag> savedTags) {
        ServerSave save = new ServerSave(level);
        Long2ObjectMap<SavedChunk> saved = new Long2ObjectOpenHashMap<>();
        savedTags.forEach((packed, tag) -> {
            SavedChunk parsed = save.parse(tag);
            if (parsed != null) {
                saved.put(packed.longValue(), parsed);
            }
        });

        long seed = BiomeManager.obfuscateSeed(level.getSeed());
        Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        List<long[]> rows = new ArrayList<>(sideChunks * sideChunks);
        for (int dz = 0; dz < sideChunks; dz++) {
            for (int dx = 0; dx < sideChunks; dx++) {
                rows.add(column(level, saved, save.hasSky(), seed, biomes, minChunkX + dx, minChunkZ + dz));
            }
        }

        return rows;
    }

    private static long[] column(ServerLevel level, Long2ObjectMap<SavedChunk> saved, boolean hasSky, long seed,
            Registry<Biome> biomes, int chunkX, int chunkZ) {
        long[] row = new long[FIELD_COUNT];
        row[CHUNK_X] = chunkX;
        row[CHUNK_Z] = chunkZ;
        LevelChunk live = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (live == null) {
            row[STATUS] = LIVE_NOT_LOADED;
            return row;
        }

        SavedChunk[] around = new SavedChunk[SavedColumn.NEIGHBOR_SIDE_SECTIONS * SavedColumn.NEIGHBOR_SIDE_SECTIONS];
        for (int dz = -SavedColumn.NEIGHBOR_REACH_SECTIONS; dz <= SavedColumn.NEIGHBOR_REACH_SECTIONS; dz++) {
            for (int dx = -SavedColumn.NEIGHBOR_REACH_SECTIONS; dx <= SavedColumn.NEIGHBOR_REACH_SECTIONS; dx++) {
                around[SavedColumn.neighborIndex(dx, dz)] = saved.get(ChunkPositions.pack(chunkX + dx, chunkZ + dz));
            }
        }

        SavedChunk center = around[SavedColumn.neighborIndex(0, 0)];
        if (center == null || SavedColumn.judge(around) != SavedColumn.Verdict.ACCEPTED) {
            row[STATUS] = SAVED_REFUSED;
            return row;
        }

        SavedColumn column = new SavedColumn(center, around, hasSky, seed);
        for (int index = 0; index < column.getSectionCount(); index++) {
            compareSection(live.getSection(index).getBiomes(), column.captureBiomeWindow(index),
                    SectionPos.of(chunkX, column.getSectionY(index), chunkZ), biomes, row);
        }

        return row;
    }

    private static void compareSection(PalettedContainerRO<Holder<Biome>> live, BiomeWindow imported,
            SectionPos section, Registry<Biome> biomes, long[] row) {
        for (int y = 0; y < SIDE_BLOCKS; y++) {
            for (int z = 0; z < SIDE_BLOCKS; z++) {
                for (int x = 0; x < SIDE_BLOCKS; x++) {
                    boolean isBand = isInBand(x) || isInBand(z);
                    Holder<Biome> expected = live.get(x, y, z);
                    Holder<Biome> actual = imported.at(x, y, z);
                    row[isBand ? BAND_BLOCKS : INTERIOR_BLOCKS]++;
                    if (Objects.equals(expected, actual)) {
                        continue;
                    }

                    row[isBand ? BAND_MISMATCHES : INTERIOR_MISMATCHES]++;
                    if (!isBand && row[INTERIOR_MISMATCHES] == 1) {
                        row[FIRST_BLOCK_X] = (long) section.minBlockX() + x;
                        row[FIRST_BLOCK_Y] = (long) section.minBlockY() + y;
                        row[FIRST_BLOCK_Z] = (long) section.minBlockZ() + z;
                        row[FIRST_LIVE_BIOME] = biomeId(biomes, expected);
                        row[FIRST_SAVED_BIOME] = biomeId(biomes, actual);
                    }
                }
            }
        }
    }

    private static boolean isInBand(int block) {
        return block < BAND_WIDTH_BLOCKS || block >= SIDE_BLOCKS - BAND_WIDTH_BLOCKS;
    }

    private static long biomeId(Registry<Biome> biomes, @Nullable Holder<Biome> biome) {
        return biome == null ? NO_BIOME : biomes.getId(biome.value());
    }

    private UpgradeBiomeReading() {
    }
}
