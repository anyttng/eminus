package com.eminus.ingest.saved;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.eminus.VanillaBootstrap;
import com.eminus.ingest.BiomeWindow;
import com.eminus.ingest.pyramid.SectionPyramid;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.CrudeIncrementalIntIdentityHashBiMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.CachedChunkBiomeResolver;
import net.minecraft.world.level.biome.NoiseBiomeChunk;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.RetroGen;
import net.minecraft.world.ticks.ProtoChunkTicks;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SavedBiomesTest {
    private static final long SEED = 0x5EED_1234_ABCDL;
    private static final int BIOME_COUNT = 5;
    private static final int MIN_SECTION_Y = -1;
    private static final int SECTIONS = 3;
    private static final int REACH = SavedColumn.NEIGHBOR_REACH_SECTIONS;
    private static final int SIDE = SectionPyramid.SECTION_SIDE_BLOCKS;
    private static final String TARGET_STATUS_KEY = "target_status";
    private static final String RERUN_KEY = "statuses_to_rerun";
    private static final String BIOMES_ID = "minecraft:biomes";
    private static final String FEATURES_ID = "minecraft:features";
    private static final String FULL_ID = "minecraft:full";

    private static final List<Holder<Biome>> HOLDERS = new ArrayList<>();
    private static LevelHeightAccessor height;
    private static PalettedContainerFactory factory;
    private static Strategy<Holder<Biome>> biomeStrategy;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
        CrudeIncrementalIntIdentityHashBiMap<Holder<Biome>> biomeIds = CrudeIncrementalIntIdentityHashBiMap.create(
                BIOME_COUNT);
        for (int biome = 0; biome < BIOME_COUNT; biome++) {
            Holder<Biome> holder = Holder.direct(null);
            HOLDERS.add(holder);
            biomeIds.add(holder);
        }

        height = LevelHeightAccessor.create(SectionPos.sectionToBlockCoord(MIN_SECTION_Y),
                SectionPos.sectionToBlockCoord(SECTIONS));
        biomeStrategy = Strategy.createForBiomes(biomeIds);
        factory = new PalettedContainerFactory(Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY),
                Blocks.AIR.defaultBlockState(), null, HOLDERS.getFirst(), Strategy.createForNoiseBiomes(biomeIds),
                null, biomeStrategy, null);
    }

    @Test
    void aChunkAwaitingItsBiomesGetsEveryBlockTheGameWritesForIt() {
        ProtoChunk[] game = new ProtoChunk[(2 * REACH + 1) * (2 * REACH + 1)];
        SavedBiomes[] saved = new SavedBiomes[game.length];
        for (int dz = -REACH; dz <= REACH; dz++) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                int index = SavedColumn.neighborIndex(dx, dz);
                boolean isAwaiting = (dx + dz) % 2 == 0;
                game[index] = isAwaiting ? awaitingChunk(dx, dz) : fullChunk(dx, dz);
                saved[index] = isAwaiting
                        ? new SavedBiomes(dx, dz, MIN_SECTION_Y, emptySections(),
                                game[index].getNoiseBiomeChunk(), factory)
                        : new SavedBiomes(dx, dz, MIN_SECTION_Y, game[index].getSections());
            }
        }

        ProtoChunk center = game[SavedColumn.neighborIndex(0, 0)];
        center.fillBiomes(new CachedChunkBiomeResolver(center, gameResolver(game), SEED));
        SavedBiomes biomes = saved[SavedColumn.neighborIndex(0, 0)];
        NoiseBiomeResolver neighbors = (quartX, quartY, quartZ) -> saved[SavedColumn.neighborIndex(
                QuartPos.toSection(quartX), QuartPos.toSection(quartZ))].noiseBiome(quartX, quartY, quartZ);

        for (int index = 0; index < SECTIONS; index++) {
            BiomeWindow window = biomes.captureWindow(index, neighbors, SEED);
            for (int y = 0; y < SIDE; y++) {
                for (int z = 0; z < SIDE; z++) {
                    for (int x = 0; x < SIDE; x++) {
                        assertSame(center.getSection(index).getBiomes().get(x, y, z), window.at(x, y, z));
                    }
                }
            }
        }
    }

    @Test
    void aChunkIsAwaitingOnlyTheBiomesRerunOnItsWayToFull() {
        assertTrue(SavedBiomes.isAwaitingBiomes(ChunkStatus.NOISE_BIOMES, retroGen(FULL_ID, BIOMES_ID)));
        assertFalse(SavedBiomes.isAwaitingBiomes(ChunkStatus.NOISE_BIOMES,
                retroGen(FULL_ID, BIOMES_ID, FEATURES_ID)));
        assertFalse(SavedBiomes.isAwaitingBiomes(ChunkStatus.NOISE_BIOMES, retroGen(FEATURES_ID, BIOMES_ID)));
        assertFalse(SavedBiomes.isAwaitingBiomes(ChunkStatus.NOISE_BIOMES, null));
        assertFalse(SavedBiomes.isAwaitingBiomes(ChunkStatus.FULL, retroGen(FULL_ID, BIOMES_ID)));
    }

    private static NoiseBiomeResolver gameResolver(ProtoChunk[] game) {
        return (quartX, quartY, quartZ) -> {
            ProtoChunk chunk = game[SavedColumn.neighborIndex(QuartPos.toSection(quartX), QuartPos.toSection(quartZ))];
            NoiseBiomeChunk grid = chunk.getNoiseBiomeChunk();
            return grid != null ? grid.getNoiseBiome(quartX, quartY, quartZ)
                    : chunk.getBiome(QuartPos.toBlock(quartX), QuartPos.toBlock(quartY), QuartPos.toBlock(quartZ));
        };
    }

    private static ProtoChunk awaitingChunk(int chunkX, int chunkZ) {
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        NoiseBiomeChunk grid = new NoiseBiomeChunk(height, pos, factory);
        grid.fillSections(factory, (quartX, quartY, quartZ) ->
                HOLDERS.get(Math.floorMod(quartX * 3 + quartY * 5 + quartZ * 7, BIOME_COUNT)), height);
        ProtoChunk chunk = new ProtoChunk(pos, UpgradeData.EMPTY, height, factory, null);
        chunk.setNoiseBiomeChunk(grid);
        return chunk;
    }

    private static ProtoChunk fullChunk(int chunkX, int chunkZ) {
        LevelChunkSection[] sections = new LevelChunkSection[SECTIONS];
        for (int index = 0; index < SECTIONS; index++) {
            int minX = SectionPos.sectionToBlockCoord(chunkX);
            int minY = SectionPos.sectionToBlockCoord(MIN_SECTION_Y + index);
            int minZ = SectionPos.sectionToBlockCoord(chunkZ);
            sections[index] = new LevelChunkSection(factory.createForBlockStates(),
                    PalettedContainer.fromInitializer(biomeStrategy, (x, y, z) -> HOLDERS.get(
                            Math.floorMod((minX + x) * 11 + (minY + y) * 13 + (minZ + z) * 17, BIOME_COUNT))));
        }

        ProtoChunk chunk = new ProtoChunk(new ChunkPos(chunkX, chunkZ), UpgradeData.EMPTY, sections,
                new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), height, factory, null);
        chunk.setPersistedStatus(ChunkStatus.FULL);
        return chunk;
    }

    private static LevelChunkSection[] emptySections() {
        LevelChunkSection[] sections = new LevelChunkSection[SECTIONS];
        for (int index = 0; index < SECTIONS; index++) {
            sections[index] = new LevelChunkSection(factory);
        }

        return sections;
    }

    private static RetroGen retroGen(String targetStatus, String... statusesToRerun) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TARGET_STATUS_KEY, targetStatus);
        ListTag rerun = new ListTag();
        for (String status : statusesToRerun) {
            rerun.add(StringTag.valueOf(status));
        }

        tag.put(RERUN_KEY, rerun);
        return RetroGen.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
    }
}
