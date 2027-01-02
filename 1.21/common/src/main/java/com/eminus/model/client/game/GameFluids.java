package com.eminus.model.client.game;

import com.eminus.model.client.game.sprite.GameSprite;
import com.eminus.model.port.FluidModel;
import com.eminus.model.port.FluidModels;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.material.FluidState;

public record GameFluids(LoaderModels loader) implements FluidModels {
    @Override
    @SuppressWarnings("ReferenceEquality")
    public FluidModel getModel(FluidState fluid) {
        return new FluidModel(new GameSprite(loader.getStillSprite(fluid), true),
                ItemBlockRenderTypes.getRenderLayer(fluid) == RenderType.translucent(),
                new GameFluidTint(loader, fluid), loader.hasOverlay(fluid));
    }
}
