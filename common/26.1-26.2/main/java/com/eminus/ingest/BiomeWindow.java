package com.eminus.ingest;

import com.eminus.mixin.accessor.BiomeManagerAccessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import org.jspecify.annotations.Nullable;

public final class BiomeWindow implements BiomeManager.NoiseBiomeSource {
    public static final int QUARTS_PER_SECTION = QuartPos.fromSection(1);
    public static final int MARGIN_QUARTS = 1;
    public static final int SIDE_QUARTS = QUARTS_PER_SECTION + 2 * MARGIN_QUARTS;

    private static final int NEIGHBOR_REACH_CHUNKS = 1;
    private static final int NEIGHBOR_SIDE_CHUNKS = 2 * NEIGHBOR_REACH_CHUNKS + 1;

    private final Holder<Biome>[] quarts;
    private final int originX;
    private final int originY;
    private final int originZ;
    private final boolean isUniform;
    private final BiomeManager manager;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    private BiomeWindow(Holder<Biome>[] quarts, int originX, int originY, int originZ, long seed) {
        this.quarts = quarts;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.isUniform = areAllSame(quarts);
        this.manager = new BiomeManager(this, seed);
    }

    @SuppressWarnings("unchecked")
    public static BiomeWindow capture(BiomeManager.NoiseBiomeSource source, int sectionX, int sectionY, int sectionZ,
            long seed) {
        int originX = QuartPos.fromSection(sectionX) - MARGIN_QUARTS;
        int originY = QuartPos.fromSection(sectionY) - MARGIN_QUARTS;
        int originZ = QuartPos.fromSection(sectionZ) - MARGIN_QUARTS;
        Holder<Biome>[] quarts = (Holder<Biome>[]) new Holder<?>[SIDE_QUARTS * SIDE_QUARTS * SIDE_QUARTS];

        for (int y = 0; y < SIDE_QUARTS; y++) {
            for (int z = 0; z < SIDE_QUARTS; z++) {
                for (int x = 0; x < SIDE_QUARTS; x++) {
                    quarts[index(x, y, z)] = source.getNoiseBiome(originX + x, originY + y, originZ + z);
                }
            }
        }

        return new BiomeWindow(quarts, originX, originY, originZ, seed);
    }

    @SuppressWarnings("NullAway")
    public static BiomeWindow captureLive(LevelChunk chunk, int sectionY) {
        Level level = chunk.getLevel();
        ChunkPos pos = chunk.getPos();
        LevelChunk[] around = new LevelChunk[NEIGHBOR_SIDE_CHUNKS * NEIGHBOR_SIDE_CHUNKS];
        for (int dz = -NEIGHBOR_REACH_CHUNKS; dz <= NEIGHBOR_REACH_CHUNKS; dz++) {
            for (int dx = -NEIGHBOR_REACH_CHUNKS; dx <= NEIGHBOR_REACH_CHUNKS; dx++) {
                around[neighborIndex(dx, dz)] = dx == 0 && dz == 0
                        ? chunk
                        : level.getChunkSource().getChunkNow(pos.x() + dx, pos.z() + dz);
            }
        }

        long seed = ((BiomeManagerAccessor) level.getBiomeManager()).eminus$biomeZoomSeed();
        return capture((quartX, quartY, quartZ) -> noiseBiome(pos, around, quartX, quartY, quartZ),
                pos.x(), sectionY, pos.z(), seed);
    }

    public static BiomeWindow captureSaved(@Nullable PalettedContainerRO<Holder<Biome>> stored,
            BiomeManager.NoiseBiomeSource source, int sectionX, int sectionY, int sectionZ, long seed) {
        return capture(source, sectionX, sectionY, sectionZ, seed);
    }

    public boolean isUniform() {
        return isUniform;
    }

    public @Nullable Holder<Biome> at(int x, int y, int z) {
        if (isUniform) {
            return quarts[0];
        }

        return manager.getBiome(pos.set(blockOrigin(originX) + x, blockOrigin(originY) + y, blockOrigin(originZ) + z));
    }

    @Override
    @SuppressWarnings("NullAway")
    public @Nullable Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        return quarts[index(quartX - originX, quartY - originY, quartZ - originZ)];
    }

    private static @Nullable Holder<Biome> noiseBiome(ChunkPos pos, LevelChunk[] around, int quartX, int quartY,
            int quartZ) {
        LevelChunk neighbor = around[neighborIndex(QuartPos.toSection(quartX) - pos.x(),
                QuartPos.toSection(quartZ) - pos.z())];
        return neighbor == null ? null : neighbor.getNoiseBiome(quartX, quartY, quartZ);
    }

    private static int neighborIndex(int dx, int dz) {
        return (dz + NEIGHBOR_REACH_CHUNKS) * NEIGHBOR_SIDE_CHUNKS + dx + NEIGHBOR_REACH_CHUNKS;
    }

    private static int blockOrigin(int windowOrigin) {
        return QuartPos.toBlock(windowOrigin + MARGIN_QUARTS);
    }

    private static int index(int x, int y, int z) {
        return (y * SIDE_QUARTS + z) * SIDE_QUARTS + x;
    }

    @SuppressWarnings("ReferenceEquality")
    private static boolean areAllSame(Holder<Biome>[] quarts) {
        for (Holder<Biome> quart : quarts) {
            if (quart != quarts[0]) {
                return false;
            }
        }

        return true;
    }
}
