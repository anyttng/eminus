package com.eminus.cell;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class TestBlocks {
    static BlockState whiteCarpet() {
        return Blocks.CARPET.pick(DyeColor.WHITE).defaultBlockState();
    }

    private TestBlocks() {
    }
}
