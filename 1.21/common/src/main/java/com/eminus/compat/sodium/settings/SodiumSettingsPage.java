package com.eminus.compat.sodium.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

import org.jspecify.annotations.Nullable;

import com.eminus.Eminus;
import com.eminus.client.settings.CustomLodScreen;
import com.eminus.client.settings.OptionCost;
import com.eminus.client.settings.SettingsText;
import com.eminus.client.settings.SliderPositions;
import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.compat.sodium.settings.mixin.VideoSettingsScreenAccessor;
import com.eminus.settings.LodShadows;
import com.eminus.settings.Settings;
import com.eminus.settings.SettingsService;
import com.eminus.settings.ShaderPackLod;

import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.structure.ModOptions;
import net.caffeinemc.mods.sodium.client.config.structure.OptionPage;
import net.caffeinemc.mods.sodium.client.config.structure.Page;
import net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class SodiumSettingsPage implements ConfigEntryPoint {
    private static final String INGESTION_ID = "ingestion";
    private static final String LOD_QUALITY_ID = "lod_quality";
    private static final String CUSTOM_LOD_ID = "custom_lod";
    private static final String FAR_RENDER_CELLS_ID = "far_render_cells";
    private static final String WORKER_THREADS_ID = "worker_threads";
    private static final String DETAIL_DISTANCE_ID = "detail_distance";
    private static final String FOG_ID = "fog";
    private static final String FADE_ID = "fade";
    private static final String SHADER_PACK_LOD_ID = "shader_pack_lod";
    private static final String LOD_ANIMATIONS_ID = "lod_animations";
    private static final String LOD_SHADOWS_ID = "lod_shadows";

    private static final int STEP = 1;

    private final List<UnaryOperator<Settings>> edits = new ArrayList<>();

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        if (!SodiumSettingsMixinPlugin.areSettingsPresent()) {
            return;
        }

        Settings defaults = Settings.defaults();
        OptionGroupBuilder general = general(builder, defaults);
        OptionGroupBuilder appearance = appearance(builder, defaults);
        OptionGroupBuilder building = building(builder, defaults);
        OptionPageBuilder page = builder.createOptionPage()
                .setName(Component.translatable(SettingsText.TITLE_KEY))
                .addOptionGroup(general)
                .addOptionGroup(appearance)
                .addOptionGroup(building);
        if (IrisShaderPack.isInstalled()) {
            page.addOptionGroup(shaderPacks(builder, defaults));
        }

        builder.registerOwnModOptions().addPage(page);
    }

    private OptionGroupBuilder general(ConfigBuilder builder, Settings defaults) {
        return builder.createOptionGroup()
                .setName(Component.translatable(SettingsText.GENERAL_CATEGORY_KEY))
                .addOption(builder.createIntegerOption(id(LOD_QUALITY_ID))
                        .setName(Component.translatable(SettingsText.LOD_QUALITY_KEY))
                        .setTooltip(position -> SettingsText.withRestart(SettingsText.lodChoiceHint(),
                                OptionCost.LOD_QUALITY))
                        .setStorageHandler(this::save)
                        .setRange(SliderPositions.FIRST, SliderPositions.LAST_LOD_CHOICE, STEP)
                        .setValueFormatter(position -> SettingsText.lodChoice(SliderPositions.getLodChoice(position)))
                        .setDefaultValue(SliderPositions.lodChoicePosition(defaults.lodChoice()))
                        .setBinding(position -> edit(settings -> settings.withLodChoice(
                                        SliderPositions.getLodChoice(position))),
                                () -> SliderPositions.lodChoicePosition(getCurrent().lodChoice())))
                .addOption(builder.createExternalButtonOption(id(CUSTOM_LOD_ID))
                        .setName(Component.translatable(SettingsText.CUSTOM_LOD_KEY))
                        .setTooltip(SettingsText.hint(SettingsText.CUSTOM_LOD_KEY))
                        .setScreenConsumer(screen -> Minecraft.getInstance().setScreen(
                                CustomLodScreen.withOwnDraft(screen, SodiumSettingsPage::returnTo))))
                .addOption(builder.createIntegerOption(id(FAR_RENDER_CELLS_ID))
                        .setName(Component.translatable(SettingsText.FAR_RENDER_CELLS_KEY))
                        .setTooltip(SettingsText.withRestart(SettingsText.hint(SettingsText.FAR_RENDER_CELLS_KEY),
                                OptionCost.LOD_DISTANCE))
                        .setStorageHandler(this::save)
                        .setRange(Settings.MIN_FAR_RENDER_CELLS, Settings.MAX_FAR_RENDER_CELLS, STEP)
                        .setValueFormatter(SettingsText::farRenderDistance)
                        .setDefaultValue(defaults.farRenderCells())
                        .setBinding(value -> edit(settings -> settings.withFarRenderCells(value)),
                                () -> getCurrent().farRenderCells()))
                .addOption(builder.createIntegerOption(id(DETAIL_DISTANCE_ID))
                        .setName(Component.translatable(SettingsText.DETAIL_DISTANCE_KEY))
                        .setTooltip(position -> SettingsText.detailDistanceHint())
                        .setStorageHandler(this::save)
                        .setRange(SliderPositions.FIRST, SliderPositions.LAST_DETAIL_DISTANCE, STEP)
                        .setValueFormatter(position -> SettingsText.detailDistance(
                                SliderPositions.getDetailDistance(position)))
                        .setDefaultValue(SliderPositions.detailDistancePosition(defaults.detailDistance()))
                        .setBinding(position -> edit(settings -> settings.withDetailDistance(
                                        SliderPositions.getDetailDistance(position))),
                                () -> SliderPositions.detailDistancePosition(getCurrent().detailDistance())))
                .addOption(builder.createBooleanOption(id(INGESTION_ID))
                        .setName(Component.translatable(SettingsText.INGESTION_KEY))
                        .setTooltip(value -> SettingsText.toggleHint(SettingsText.INGESTION_KEY))
                        .setStorageHandler(this::save)
                        .setDefaultValue(defaults.isIngestionOn())
                        .setBinding(value -> edit(settings -> settings.withIngestion(value)),
                                () -> getCurrent().isIngestionOn()));
    }

    private OptionGroupBuilder appearance(ConfigBuilder builder, Settings defaults) {
        return builder.createOptionGroup()
                .setName(Component.translatable(SettingsText.APPEARANCE_CATEGORY_KEY))
                .addOption(builder.createBooleanOption(id(FOG_ID))
                        .setName(Component.translatable(SettingsText.FOG_KEY))
                        .setTooltip(value -> SettingsText.toggleHint(SettingsText.FOG_KEY))
                        .setStorageHandler(this::save)
                        .setDefaultValue(defaults.hasFog())
                        .setBinding(value -> edit(settings -> settings.withFog(value)),
                                () -> getCurrent().hasFog()))
                .addOption(builder.createBooleanOption(id(FADE_ID))
                        .setName(Component.translatable(SettingsText.FADE_KEY))
                        .setTooltip(value -> SettingsText.toggleHint(SettingsText.FADE_KEY))
                        .setStorageHandler(this::save)
                        .setDefaultValue(defaults.hasFade())
                        .setBinding(value -> edit(settings -> settings.withFade(value)),
                                () -> getCurrent().hasFade()));
    }

    private OptionGroupBuilder building(ConfigBuilder builder, Settings defaults) {
        return builder.createOptionGroup()
                .setName(Component.translatable(SettingsText.BUILDING_CATEGORY_KEY))
                .addOption(builder.createIntegerOption(id(WORKER_THREADS_ID))
                        .setName(Component.translatable(SettingsText.WORKER_THREADS_KEY))
                        .setTooltip(SettingsText.hint(SettingsText.WORKER_THREADS_KEY))
                        .setStorageHandler(this::save)
                        .setRange(Settings.MIN_WORKER_THREAD_COUNT, Settings.MAX_WORKER_THREAD_COUNT, STEP)
                        .setValueFormatter(SodiumSettingsPage::number)
                        .setDefaultValue(defaults.workerThreadCount())
                        .setBinding(value -> edit(settings -> settings.withWorkerThreadCount(value)),
                                () -> getCurrent().workerThreadCount()));
    }

    private OptionGroupBuilder shaderPacks(ConfigBuilder builder, Settings defaults) {
        return builder.createOptionGroup()
                .setName(Component.translatable(SettingsText.SHADER_PACKS_CATEGORY_KEY))
                .addOption(builder.createEnumOption(id(SHADER_PACK_LOD_ID), ShaderPackLod.class)
                        .setName(Component.translatable(SettingsText.SHADER_PACK_LOD_KEY))
                        .setTooltip(value -> SettingsText.withRestart(SettingsText.shaderPackLodHint(),
                                OptionCost.SHADER_PACK_LOD))
                        .setStorageHandler(this::save)
                        .setElementNameProvider(SettingsText::shaderPackLod)
                        .setDefaultValue(defaults.shaderPackLod())
                        .setBinding(value -> edit(settings -> settings.withShaderPackLod(value)),
                                () -> getCurrent().shaderPackLod()))
                .addOption(builder.createBooleanOption(id(LOD_ANIMATIONS_ID))
                        .setName(Component.translatable(SettingsText.LOD_ANIMATIONS_KEY))
                        .setTooltip(value -> SettingsText.withRestart(
                                SettingsText.toggleHint(SettingsText.LOD_ANIMATIONS_KEY), OptionCost.LOD_ANIMATIONS))
                        .setImpact(impact(OptionCost.LOD_ANIMATIONS))
                        .setStorageHandler(this::save)
                        .setDefaultValue(defaults.areLodAnimationsOn())
                        .setBinding(value -> edit(settings -> settings.withLodAnimations(value)),
                                () -> getCurrent().areLodAnimationsOn()))
                .addOption(builder.createEnumOption(id(LOD_SHADOWS_ID), LodShadows.class)
                        .setName(Component.translatable(SettingsText.LOD_SHADOWS_KEY))
                        .setTooltip(value -> SettingsText.lodShadowsHint())
                        .setImpact(impact(OptionCost.LOD_SHADOWS))
                        .setStorageHandler(this::save)
                        .setElementNameProvider(SettingsText::lodShadows)
                        .setDefaultValue(defaults.lodShadows())
                        .setBinding(value -> edit(settings -> settings.withLodShadows(value)),
                                () -> getCurrent().lodShadows()));
    }

    private void edit(UnaryOperator<Settings> edit) {
        edits.add(edit);
    }

    private void save() {
        Settings updated = getCurrent();
        for (UnaryOperator<Settings> edit : edits) {
            updated = edit.apply(updated);
        }

        edits.clear();
        SettingsService.get().update(updated);
    }

    private static void returnTo(Screen sodium) {
        Minecraft client = Minecraft.getInstance();
        try {
            OptionPage page = ownPage();
            boolean isGated = sodium instanceof VideoSettingsScreenAccessor;
            Eminus.LOGGER.info("[eminus/sodium-settings] return path={} accessor={} page_found={}",
                    isGated && page != null ? "own_page" : "first_page", isGated, page != null);
            if (sodium instanceof VideoSettingsScreenAccessor accessor && page != null) {
                client.setScreen(VideoSettingsScreen.createScreen(accessor.eminus$prevScreen(), page));
                return;
            }

            ConfigManager.CONFIG.resetAllOptionsFromBindings();
        } catch (LinkageError changed) {
            Eminus.LOGGER.warn("Sodium's screen could not be reopened on Eminus's page after Custom LOD Quality;"
                    + " its options show as they were until it is opened again: {}", changed.toString());
        }

        client.setScreen(sodium);
    }

    private static @Nullable OptionPage ownPage() {
        for (ModOptions mod : ConfigManager.CONFIG.getModOptions()) {
            if (!Eminus.MODID.equals(mod.configId())) {
                continue;
            }

            for (Page page : mod.pages()) {
                if (page instanceof OptionPage options) {
                    return options;
                }
            }
        }

        return null;
    }

    private static Settings getCurrent() {
        return SettingsService.get().getSettings();
    }

    private static OptionImpact impact(OptionCost cost) {
        return switch (Objects.requireNonNull(cost.getImpact())) {
            case LOW -> OptionImpact.LOW;
            case MEDIUM -> OptionImpact.MEDIUM;
            case HIGH -> OptionImpact.HIGH;
        };
    }

    private static Component number(int value) {
        return Component.literal(String.valueOf(value));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Eminus.MODID, path);
    }
}
