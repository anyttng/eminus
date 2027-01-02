package com.eminus.mesh.model;

import net.minecraft.world.level.block.state.BlockState;

final class StateLight {
    static boolean isPermeable(BlockState state) {
        return state.isLightPermeable();
    }

    private StateLight() {
    }
}
