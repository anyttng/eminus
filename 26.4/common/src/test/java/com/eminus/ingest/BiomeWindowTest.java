package com.eminus.ingest;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.eminus.VanillaBootstrap;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BiomeWindowTest {
    private static final long SEED = 0x5EED_1234_ABCDL;
    private static final int BIOME_COUNT = 5;
    private static final int[][] SECTIONS = {{0, 0, 0}, {-1, 4, -1}, {3, -2, -7}};

    private static final List<Holder<Biome>> HOLDERS = new ArrayList<>();

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
        for (int biome = 0; biome < BIOME_COUNT; biome++) {
            HOLDERS.add(Holder.direct(null));
        }
    }

    @Test
    void everyBlockOfTheSectionGetsTheBiomeTheGameGivesIt() {
        NoiseBiomeResolver world = (quartX, quartY, quartZ) ->
                HOLDERS.get(Math.floorMod(quartX * 3 + quartY * 5 + quartZ * 7, BIOME_COUNT));
        BiomeManager game = new BiomeManager(world, SEED);

        for (int[] section : SECTIONS) {
            BiomeWindow window = BiomeWindow.capture(world, section[0], section[1], section[2], SEED);
            for (int y = 0; y < SectionPyramid.SECTION_SIDE_BLOCKS; y++) {
                for (int z = 0; z < SectionPyramid.SECTION_SIDE_BLOCKS; z++) {
                    for (int x = 0; x < SectionPyramid.SECTION_SIDE_BLOCKS; x++) {
                        assertSame(game.getBiome(SectionPos.sectionToBlockCoord(section[0]) + x,
                                SectionPos.sectionToBlockCoord(section[1]) + y,
                                SectionPos.sectionToBlockCoord(section[2]) + z), window.at(x, y, z));
                    }
                }
            }
        }
    }

    @Test
    void aBlockWhoseChosenSampleLiesInAMissingChunkHasNoBiome() {
        NoiseBiomeResolver world = (quartX, quartY, quartZ) -> quartX < QuartPos.fromSection(1)
                ? HOLDERS.get(Math.floorMod(quartZ, BIOME_COUNT))
                : null;
        BiomeManager game = new BiomeManager(world, SEED);
        BiomeWindow window = BiomeWindow.capture(world, 0, 0, 0, SEED);
        int missing = 0;

        for (int y = 0; y < SectionPyramid.SECTION_SIDE_BLOCKS; y++) {
            for (int z = 0; z < SectionPyramid.SECTION_SIDE_BLOCKS; z++) {
                for (int x = 0; x < SectionPyramid.SECTION_SIDE_BLOCKS; x++) {
                    Holder<Biome> expected = game.getBiome(x, y, z);
                    assertSame(expected, window.at(x, y, z));
                    if (expected == null) {
                        missing++;
                    }
                }
            }
        }

        assertTrue(missing > 0);
        assertTrue(missing < SectionPyramid.SECTION_SIDE_BLOCKS * SectionPyramid.SECTION_SIDE_BLOCKS * SectionPyramid.SECTION_SIDE_BLOCKS);
    }

    @Test
    void aWindowOfOneBiomeAnswersIt() {
        Holder<Biome> only = HOLDERS.getFirst();
        BiomeWindow window = BiomeWindow.capture((quartX, quartY, quartZ) -> only, 2, 1, -3, SEED);

        assertSame(only, window.at(0, 0, 0));
        assertSame(only, window.at(SectionPyramid.SECTION_SIDE_BLOCKS - 1, 7, 9));
    }

    @Test
    void aSavedSectionWithoutStoredBiomesHasNoBiome() {
        BiomeWindow window = BiomeWindow.captureSaved(null, (quartX, quartY, quartZ) -> HOLDERS.getFirst(), 0, 0, 0,
                SEED);

        assertNull(window.at(0, 0, 0));
        assertNull(window.at(SectionPyramid.SECTION_SIDE_BLOCKS - 1, 7, 9));
    }
}
