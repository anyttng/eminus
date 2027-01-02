package com.eminus.model.client;

import com.eminus.cell.state.LevelOpacity;
import com.eminus.cell.state.StateTable;
import com.eminus.model.FluidBaker;
import com.eminus.model.ModelBaker;
import com.eminus.model.ModelBakery;
import com.eminus.model.PackBlocks;
import com.eminus.model.client.game.GameModels;
import com.eminus.model.client.game.sprite.SpriteMips;
import com.eminus.model.port.VariantDraw;
import com.eminus.model.raster.SpriteTexels;
import com.eminus.model.tint.BiomeColors;
import com.eminus.settings.SettingsService;
import com.eminus.settings.lod.GrassAndFlowers;
import com.eminus.settings.lod.LodQuality;

import net.minecraft.client.Minecraft;

public record ClientBakery(ModelBakery bakery, BiomeColors colors, boolean areLeavesSeeThrough,
        GrassAndFlowers grassAndFlowers, VariantDraw variantDraw) {
    public static ClientBakery start(Minecraft client) {
        return start(client, PackBlocks.NONE);
    }

    public static ClientBakery start(Minecraft client, PackBlocks packBlocks) {
        return start(client, SettingsService.get().getSettings().lodQuality().areLeavesSeeThrough(), packBlocks);
    }

    public static ClientBakery start(Minecraft client, boolean areLeavesSeeThrough) {
        return start(client, areLeavesSeeThrough, PackBlocks.NONE);
    }

    public static ClientBakery start(Minecraft client, boolean areLeavesSeeThrough, PackBlocks packBlocks) {
        GameModels game = GameModels.of(client, areLeavesSeeThrough);
        SpriteTexels sprites = new SpriteTexels();
        BiomeColors colors = new BiomeColors(game.biomes());
        LodQuality quality = SettingsService.get().getSettings().lodQuality();
        GrassAndFlowers grassAndFlowers = quality.grassAndFlowers();
        ModelBakery bakery = ModelBakery.start(new ModelBaker(game.blocks(), game.tints(),
                new FluidBaker(game.fluids(), sprites), sprites, colors, grassAndFlowers, quality.hasFullShapes()),
                packBlocks, SpriteMips::blend);
        return new ClientBakery(bakery, colors, areLeavesSeeThrough, grassAndFlowers, game.blocks().getVariantDraw());
    }

    public LevelOpacity opacity(StateTable states) {
        return LevelOpacity.of(states, areLeavesSeeThrough);
    }

    public void stop() {
        bakery.stop();
    }
}
