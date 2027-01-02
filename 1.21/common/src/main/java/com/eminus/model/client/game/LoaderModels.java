package com.eminus.model.client.game;

import java.util.List;

import com.eminus.model.client.game.quad.LayeredQuad;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public interface LoaderModels {
    void quads(BlockState state, BakedModel model, RandomSource random, List<? super LayeredQuad> into);

    TextureAtlasSprite getStillSprite(FluidState fluid);

    boolean hasOverlay(FluidState fluid);

    int fluidTint(FluidState fluid, BlockAndTintGetter level, BlockPos pos);
}
