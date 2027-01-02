package com.eminus.cell.state;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class PlaceholderBlock {
    static BlockState state() {
        return Blocks.CONCRETE.pick(DyeColor.MAGENTA).defaultBlockState();
    }

    private PlaceholderBlock() {
    }
}
