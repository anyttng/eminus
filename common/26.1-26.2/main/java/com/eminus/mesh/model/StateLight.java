package com.eminus.mesh.model;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

final class StateLight {
    static boolean isPermeable(BlockState state) {
        return !state.isViewBlocking(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) || state.getLightDampening() == 0;
    }

    private StateLight() {
    }
}
