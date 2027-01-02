package com.eminus.cell.rig;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class TestBlocks {
    public static BlockState whiteCarpet() {
        return Blocks.CARPET.pick(DyeColor.WHITE).defaultBlockState();
    }

    private TestBlocks() {
    }
}
