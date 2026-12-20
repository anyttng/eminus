package com.eminus.model;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.VanillaBootstrap;

import net.minecraft.world.level.block.Blocks;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LeafLitterAndWildflowersTest {
    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void fallenLeavesAndWildflowersAreGroundCovers() {
        assertTrue(ModelBakerTest.isGroundCover(Blocks.LEAF_LITTER,
                ModelBakerTest.plane(ModelBakerTest.LITTER_HEIGHT_VOXELS, ModelBakerTest.HALF)));
        assertTrue(ModelBakerTest.isGroundCover(Blocks.WILDFLOWERS, ModelBakerTest.flowerBed()));
    }
}
