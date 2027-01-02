package com.eminus.cell.state;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class PlaceholderBlock {
    static BlockState state() {
        return Blocks.MAGENTA_CONCRETE.defaultBlockState();
    }

    private PlaceholderBlock() {
    }
}
