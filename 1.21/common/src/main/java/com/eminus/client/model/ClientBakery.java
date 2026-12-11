package com.eminus.client.model;

import com.eminus.cell.LevelOpacity;
import com.eminus.cell.StateTable;
import com.eminus.client.model.game.GameModels;
import com.eminus.client.model.game.SpriteMips;
import com.eminus.model.BiomeColors;
import com.eminus.model.FluidBaker;
import com.eminus.model.ModelBaker;
import com.eminus.model.ModelBakery;
import com.eminus.model.PackBlocks;
import com.eminus.model.SpriteTexels;
import com.eminus.model.port.VariantDraw;
import com.eminus.settings.GrassAndFlowers;
import com.eminus.settings.LodQuality;
import com.eminus.settings.SettingsService;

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
