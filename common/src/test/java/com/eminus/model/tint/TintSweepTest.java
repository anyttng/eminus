package com.eminus.model.tint;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import com.eminus.VanillaBootstrap;
import com.eminus.model.port.BlockTints;
import com.eminus.model.port.TintBiome;
import com.eminus.model.port.TintSource;
import com.eminus.model.rig.FakeBiome;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TintSweepTest {
    private static final int BIOME_COUNT = 3;
    private static final int SET_COUNT = 10;
    private static final int BIOME_STEP = 100;
    private static final int SPRUCE = 0xFF61_9961;
    private static final int WHITE = 0xFFFF_FFFF;
    private static final int RGB_MASK = 0x00FF_FFFF;

    private static final UnaryOperator<BlockState> OWN_SHAPE = UnaryOperator.identity();

    private static List<Block> blocks;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
        blocks = BuiltInRegistries.BLOCK.stream().limit(SET_COUNT * (SET_COUNT + 1) / 2).toList();
    }

    @Test
    void everySetKeepsARowAndTheSetUsedByTheMostBlocksTakesTheFirst() {
        Map<Block, TintSource> byBlock = new HashMap<>();
        List<TintSource> sources = new ArrayList<>();
        int next = 0;

        for (int set = 0; set < SET_COUNT; set++) {
            TintSource source = varying(set);
            sources.add(source);
            for (Block user : blocks.subList(next, next + set + 1)) {
                byBlock.put(user, source);
            }

            next += set + 1;
        }

        BiomeColors colors = colors();
        TintSweep.sweep(states(blocks), tints(byBlock), TintSweepTest::noFluidTints, OWN_SHAPE, colors);

        assertEquals(SET_COUNT, colors.getRowCount());
        assertEquals(Tint.row(0), colors.resolve(sources.get(SET_COUNT - 1), blocks.getLast().defaultBlockState()));
        assertEquals(Tint.row(SET_COUNT - 1), colors.resolve(sources.getFirst(), blocks.getFirst().defaultBlockState()));
    }

    @Test
    void aConstantSetTakesARowAndAWhiteOneTakesNone() {
        TintSource spruce = (state, biome, position) -> SPRUCE;
        TintSource blank = (state, biome, position) -> WHITE;
        Map<Block, TintSource> byBlock = Map.of(blocks.get(0), spruce, blocks.get(1), blank);

        BiomeColors colors = colors();
        TintSweep.sweep(states(blocks.subList(0, 2)), tints(byBlock), TintSweepTest::noFluidTints, OWN_SHAPE,
                colors);

        assertEquals(1, colors.getRowCount());
        assertEquals(Tint.row(0), colors.resolve(spruce, blocks.get(0).defaultBlockState()));
        assertEquals(SPRUCE & RGB_MASK, colors.constant(0));
        assertEquals(Tint.UNTINTED, colors.resolve(blank, blocks.get(1).defaultBlockState()));
    }

    @Test
    void aSourceThatThrowsTakesNoRowAndTheOthersKeepTheirs() {
        TintSource spruce = (state, biome, position) -> SPRUCE;
        TintSource throwing = (state, biome, position) -> {
            throw new IllegalStateException();
        };
        Map<Block, TintSource> byBlock = Map.of(blocks.get(0), spruce, blocks.get(1), throwing);

        BiomeColors colors = colors();
        TintSweep.sweep(states(blocks.subList(0, 2)), tints(byBlock), TintSweepTest::noFluidTints, OWN_SHAPE,
                colors);

        assertEquals(1, colors.getRowCount());
        assertEquals(Tint.row(0), colors.resolve(spruce, blocks.get(0).defaultBlockState()));
        assertEquals(Tint.UNTINTED, colors.resolve(throwing, blocks.get(1).defaultBlockState()));
    }

    @Test
    void theSameStatesSweptInAnotherOrderGiveTheSameRows() {
        Map<Block, TintSource> byBlock = new HashMap<>();
        List<TintSource> sources = new ArrayList<>();
        List<Block> users = blocks.subList(0, SET_COUNT);

        for (int set = 0; set < SET_COUNT; set++) {
            TintSource source = varying(set);
            sources.add(source);
            byBlock.put(users.get(set), source);
        }

        BiomeColors forward = colors();
        BiomeColors backward = colors();
        TintSweep.sweep(states(users), tints(byBlock), TintSweepTest::noFluidTints, OWN_SHAPE, forward);
        TintSweep.sweep(states(users.reversed()), tints(byBlock), TintSweepTest::noFluidTints, OWN_SHAPE, backward);

        for (int set = 0; set < SET_COUNT; set++) {
            BlockState state = users.get(set).defaultBlockState();
            assertEquals(forward.resolve(sources.get(set), state), backward.resolve(sources.get(set), state));
        }
    }

    private static BiomeColors colors() {
        List<TintBiome> biomes = new ArrayList<>();
        for (int biome = 0; biome < BIOME_COUNT; biome++) {
            biomes.add(new FakeBiome(biome));
        }

        return new BiomeColors(biomes);
    }

    private static BlockTints tints(Map<Block, TintSource> byBlock) {
        return new BlockTints() {
            @Override
            public List<TintSource> getSources(BlockState state) {
                TintSource source = byBlock.get(state.getBlock());
                return source == null ? List.of() : List.of(source);
            }

            @Override
            public @Nullable TintSource source(BlockState state, int layer) {
                return byBlock.get(state.getBlock());
            }
        };
    }

    private static List<BlockState> states(List<Block> blocks) {
        return blocks.stream().map(Block::defaultBlockState).toList();
    }

    private static TintSource varying(int set) {
        return (state, biome, position) -> ((FakeBiome) biome).index() * BIOME_STEP + set;
    }

    private static @Nullable TintSource noFluidTints(FluidState fluid) {
        return null;
    }
}
