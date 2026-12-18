package com.eminus.model;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;

final class VegetationBlocks {
    static boolean isVegetation(Block block) {
        return block instanceof BushBlock;
    }

    private VegetationBlocks() {
    }
}
