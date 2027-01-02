package com.eminus.mesh.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.state.Dictionary;
import com.eminus.model.port.TintBiome;
import com.eminus.model.port.TintSource;
import com.eminus.model.tint.BiomeColors;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BakeryTintsTest {
    private static final String PLAINS = "minecraft:plains";
    private static final String JUNGLE = "minecraft:jungle";
    private static final int PLAINS_GREEN = 0x91BD59;
    private static final int JUNGLE_GREEN = 0x59C93C;
    private static final int ROW = 0;
    private static final int FIRST_ID = 0;

    private record NamedBiome(String name) implements TintBiome {
        @Override
        public boolean isPositional() {
            return false;
        }
    }

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void aBiomeRegisteredAfterItWasAskedForGetsItsColor() {
        TintSource grass = (state, biome, position) -> biome.name().equals(JUNGLE) ? JUNGLE_GREEN : PLAINS_GREEN;
        BlockState state = Blocks.GRASS_BLOCK.defaultBlockState();
        BiomeColors colors = new BiomeColors(List.of(new NamedBiome(PLAINS), new NamedBiome(JUNGLE)));
        colors.assign(List.of(colors.sample(grass, state)));
        Dictionary<String> biomes = new Dictionary<>((id, name) -> { });
        BakeryTints tints = new BakeryTints(colors, biomes);

        assertEquals(BiomeTints.NO_COLOR, tints.color(ROW, FIRST_ID, BlockPos.ZERO));

        assertEquals(FIRST_ID, biomes.register(JUNGLE));
        assertEquals(JUNGLE_GREEN, tints.color(ROW, FIRST_ID, BlockPos.ZERO));
    }
}
