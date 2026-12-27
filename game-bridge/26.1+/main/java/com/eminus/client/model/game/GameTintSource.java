package com.eminus.client.model.game;

import com.eminus.model.port.TintBiome;
import com.eminus.model.port.TintSource;

import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

record GameTintSource(BlockTintSource source) implements TintSource {
    @Override
    public int color(BlockState state, TintBiome biome, BlockPos position) {
        return source.colorInWorld(state, (BlockAndTintGetter) biome, position);
    }
}
