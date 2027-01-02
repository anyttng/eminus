package com.eminus.mesh.quad;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class StateOffset {
    static Vec3 offsetAt(BlockState state, BlockPos pos) {
        return state.getOffset(EmptyBlockGetter.INSTANCE, pos);
    }

    private StateOffset() {
    }
}
