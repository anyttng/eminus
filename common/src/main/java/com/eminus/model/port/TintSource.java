package com.eminus.model.port;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface TintSource {
    int SAMPLE_Y = 0;

    int color(BlockState state, TintBiome biome, BlockPos position);
}
