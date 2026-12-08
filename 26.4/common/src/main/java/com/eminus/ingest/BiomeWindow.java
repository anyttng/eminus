package com.eminus.ingest;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

import org.jspecify.annotations.Nullable;

public abstract sealed class BiomeWindow {
    public static final int QUARTS_PER_SECTION = QuartPos.fromSection(1);
    public static final int MARGIN_QUARTS = 1;
    public static final int SIDE_QUARTS = QUARTS_PER_SECTION + 2 * MARGIN_QUARTS;

    public static BiomeWindow captureLive(LevelChunk chunk, int sectionY) {
        return new Stored(chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY)).getBiomes().copy());
    }

    public static BiomeWindow captureSaved(@Nullable PalettedContainerRO<Holder<Biome>> stored,
            NoiseBiomeResolver source, int sectionX, int sectionY, int sectionZ, long seed) {
        return new Stored(stored);
    }

    @SuppressWarnings("unchecked")
    public static BiomeWindow capture(NoiseBiomeResolver source, int sectionX, int sectionY, int sectionZ,
            long seed) {
        int originX = QuartPos.fromSection(sectionX) - MARGIN_QUARTS;
        int originY = QuartPos.fromSection(sectionY) - MARGIN_QUARTS;
        int originZ = QuartPos.fromSection(sectionZ) - MARGIN_QUARTS;
        Holder<Biome>[] quarts = (Holder<Biome>[]) new Holder<?>[SIDE_QUARTS * SIDE_QUARTS * SIDE_QUARTS];

        for (int y = 0; y < SIDE_QUARTS; y++) {
            for (int z = 0; z < SIDE_QUARTS; z++) {
                for (int x = 0; x < SIDE_QUARTS; x++) {
                    quarts[Zoomed.index(x, y, z)] = source.getNoiseBiome(originX + x, originY + y, originZ + z);
                }
            }
        }

        return new Zoomed(quarts, originX, originY, originZ, seed);
    }

    public abstract @Nullable Holder<Biome> at(int x, int y, int z);

    private static final class Stored extends BiomeWindow {
        private final @Nullable PalettedContainerRO<Holder<Biome>> biomes;

        private Stored(@Nullable PalettedContainerRO<Holder<Biome>> biomes) {
            this.biomes = biomes;
        }

        @Override
        public @Nullable Holder<Biome> at(int x, int y, int z) {
            return biomes == null ? null : biomes.get(x, y, z);
        }
    }

    private static final class Zoomed extends BiomeWindow implements NoiseBiomeResolver {
        private final Holder<Biome>[] quarts;
        private final int originX;
        private final int originY;
        private final int originZ;
        private final boolean isUniform;
        private final BiomeManager manager;

        private Zoomed(Holder<Biome>[] quarts, int originX, int originY, int originZ, long seed) {
            this.quarts = quarts;
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.isUniform = areAllSame(quarts);
            this.manager = new BiomeManager(this, seed);
        }

        @Override
        public @Nullable Holder<Biome> at(int x, int y, int z) {
            if (isUniform) {
                return quarts[0];
            }

            return manager.getBiome(blockOrigin(originX) + x, blockOrigin(originY) + y, blockOrigin(originZ) + z);
        }

        @Override
        @SuppressWarnings("NullAway")
        public @Nullable Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
            return quarts[index(quartX - originX, quartY - originY, quartZ - originZ)];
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
}
