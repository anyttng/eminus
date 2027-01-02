package com.eminus.model;

import java.util.List;

import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.BakedState;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

@FunctionalInterface
public interface StateBaker {
    BakedState bake(BlockState state);

    default @Nullable BakedState bakeCoarseTwin(BlockState state) {
        return null;
    }

    default boolean isFluidOverlaid(BlockState state) {
        return false;
    }

    default void pick(BlockState state, RandomSource random, List<Object> parts) {
        throw new UnsupportedOperationException("This baker classifies no state as positional.");
    }

    default BakedModel bakeParts(BlockState state, List<Object> parts) {
        throw new UnsupportedOperationException("This baker classifies no state as positional.");
    }

    default @Nullable BakedModel bakeCoarseTwinParts(BlockState state, List<Object> parts) {
        return null;
    }
}
