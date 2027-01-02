package com.eminus.model.client.game;

import java.util.List;

import com.eminus.model.port.BlockModels;
import com.eminus.model.port.BlockTints;
import com.eminus.model.port.FluidModels;
import com.eminus.model.port.TintBiome;
import com.eminus.model.tint.GrassVariation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.registries.Registries;

import org.jspecify.annotations.Nullable;

public record GameModels(BlockModels blocks, BlockTints tints, FluidModels fluids, List<TintBiome> biomes) {
    public static GameModels of(Minecraft client, boolean areLeavesSeeThrough) {
        ModelManager manager = client.getModelManager();
        return new GameModels(new GameBlockModels(manager.getBlockStateModelSet(), areLeavesSeeThrough),
                new GameTints(client.getBlockColors()), new GameFluids(manager.getFluidStateModelSet()),
                biomes(client.level));
    }

    private static List<TintBiome> biomes(@Nullable ClientLevel level) {
        if (level == null) {
            return List.of();
        }

        return level.registryAccess().lookupOrThrow(Registries.BIOME).listElements()
                .<TintBiome>map(biome -> new BakeLevel(biome.value(), biome.key().identifier().toString(),
                        GrassVariation.isPositional(biome.value().getSpecialEffects().grassColorModifier())))
                .toList();
    }
}
