package com.eminus.mesh.model;

import net.minecraft.world.level.material.FluidState;

final class FluidKinds {
    static boolean isSame(FluidState fluid, FluidState other) {
        return fluid.getType().isSame(other.getType());
    }

    private FluidKinds() {
    }
}
