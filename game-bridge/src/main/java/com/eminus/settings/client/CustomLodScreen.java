package com.eminus.settings.client;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static com.eminus.settings.client.SettingsText.BLOCK_SHAPES_KEY;
import static com.eminus.settings.client.SettingsText.CORNER_OCCLUSION_KEY;
import static com.eminus.settings.client.SettingsText.CUSTOM_LOD_TITLE_KEY;
import static com.eminus.settings.client.SettingsText.GRASS_AND_FLOWERS_KEY;
import static com.eminus.settings.client.SettingsText.LEAVES_KEY;
import static com.eminus.settings.client.SettingsText.LIGHTING_CATEGORY_KEY;
import static com.eminus.settings.client.SettingsText.NEAREST_VOXEL_KEY;
import static com.eminus.settings.client.SettingsText.RESOLUTION_CATEGORY_KEY;
import static com.eminus.settings.client.SettingsText.TEXTURES_KEY;
import static com.eminus.settings.client.SettingsText.VEGETATION_CATEGORY_KEY;
import static com.eminus.settings.client.SettingsText.tooltip;

import com.eminus.settings.Settings;
import com.eminus.settings.SettingsDraft;
import com.eminus.settings.SettingsService;
import com.eminus.settings.lod.CornerOcclusion;
import com.eminus.settings.lod.GrassAndFlowers;
import com.eminus.settings.lod.LeafMode;
import com.eminus.settings.lod.LodQuality;
import com.mojang.serialization.Codec;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class CustomLodScreen extends DraftOptionsScreen {
    private static final boolean SHOULD_APPLY_ON_RELEASE = false;

    private final OptionInstance<Integer> nearestVoxel;
    private final OptionInstance<Boolean> leaves;
    private final OptionInstance<GrassAndFlowers> grassAndFlowers;
    private final OptionInstance<Boolean> textures;
    private final OptionInstance<Boolean> blockShapes;
    private final OptionInstance<CornerOcclusion> cornerOcclusion;

    private CustomLodScreen(Screen lastScreen, SettingsDraft draft, boolean isHoldingDraft, Consumer<Screen> back) {
        super(lastScreen, Component.translatable(CUSTOM_LOD_TITLE_KEY), draft, isHoldingDraft, back);

        LodQuality quality = draft.getSettings().lodQuality();

        this.nearestVoxel = new OptionInstance<>(NEAREST_VOXEL_KEY,
                tooltip(SettingsText.withCost(SettingsText.hint(NEAREST_VOXEL_KEY), OptionCost.VOXEL_SIZE)),
                (caption, level) -> Options.genericValueLabel(caption, SettingsText.nearestVoxel(level)),
                new OptionInstance.IntRange(LodQuality.MIN_STORED_LEVEL, LodQuality.MAX_STORED_LEVEL,
                        SHOULD_APPLY_ON_RELEASE),
                quality.storedLevel(), level -> apply(lod -> lod.withStoredLevel(level)));
        this.leaves = OptionInstance.createBoolean(LEAVES_KEY,
                tooltip(SettingsText.withCost(SettingsText.toggleHint(LEAVES_KEY), OptionCost.LEAVES)),
                quality.leaves() == LeafMode.SEE_THROUGH,
                isSeeThrough -> apply(lod -> lod.withLeaves(LeafMode.of(isSeeThrough))));
        this.grassAndFlowers = new OptionInstance<>(GRASS_AND_FLOWERS_KEY,
                tooltip(SettingsText.withCost(SettingsText.grassAndFlowersHint(), OptionCost.GRASS_AND_FLOWERS)),
                (caption, value) -> SettingsText.grassAndFlowers(value),
                new OptionInstance.Enum<>(List.of(GrassAndFlowers.values()),
                        Codec.STRING.xmap(key -> GrassAndFlowers.fromKey(key)
                                        .orElse(Settings.DEFAULT_CUSTOM_LOD.grassAndFlowers()),
                                GrassAndFlowers::getKey)),
                quality.grassAndFlowers(), value -> apply(lod -> lod.withGrassAndFlowers(value)));
        this.textures = new OptionInstance<>(TEXTURES_KEY,
                tooltip(SettingsText.withCost(SettingsText.texturesHint(), OptionCost.TEXTURES)),
                (caption, isFull) -> SettingsText.textures(isFull),
                OptionInstance.BOOLEAN_VALUES, quality.hasFullTextures(),
                isFull -> apply(lod -> lod.withFullTextures(isFull)));
        this.blockShapes = new OptionInstance<>(BLOCK_SHAPES_KEY,
                tooltip(SettingsText.withCost(SettingsText.blockShapesHint(), OptionCost.BLOCK_SHAPES)),
                (caption, isFull) -> SettingsText.blockShapes(isFull),
                OptionInstance.BOOLEAN_VALUES, quality.hasFullShapes(),
                isFull -> apply(lod -> lod.withFullShapes(isFull)));
        this.cornerOcclusion = new OptionInstance<>(CORNER_OCCLUSION_KEY,
                tooltip(SettingsText.withCost(SettingsText.cornerOcclusionHint(), OptionCost.CORNER_OCCLUSION)),
                (caption, value) -> SettingsText.cornerOcclusion(value),
                new OptionInstance.Enum<>(List.of(CornerOcclusion.values()),
                        Codec.STRING.xmap(key -> CornerOcclusion.fromKey(key)
                                        .orElse(Settings.DEFAULT_CUSTOM_LOD.cornerOcclusion()),
                                CornerOcclusion::getKey)),
                quality.cornerOcclusion(), value -> apply(lod -> lod.withCornerOcclusion(value)));
    }

    public static CustomLodScreen withOwnDraft(Screen lastScreen, Consumer<Screen> back) {
        return new CustomLodScreen(lastScreen, SettingsDraft.of(SettingsService.get()), IS_HOLDING_DRAFT, back);
    }

    static CustomLodScreen sharingDraft(SettingsScreen parent) {
        return new CustomLodScreen(parent, parent.draft, !IS_HOLDING_DRAFT, DraftOptionsScreen::open);
    }

    @Override
    protected void addOptions() {
        this.addHeader(RESOLUTION_CATEGORY_KEY);
        this.optionsList().addBig(this.nearestVoxel);
        this.optionsList().addBig(this.textures);
        this.optionsList().addBig(this.blockShapes);
        this.addHeader(VEGETATION_CATEGORY_KEY);
        this.optionsList().addBig(this.leaves);
        this.optionsList().addBig(this.grassAndFlowers);
        this.addHeader(LIGHTING_CATEGORY_KEY);
        this.optionsList().addBig(this.cornerOcclusion);
    }

    private void apply(UnaryOperator<LodQuality> edit) {
        this.edit(settings -> settings.withEditedLod(edit));
    }
}
