package com.eminus.settings;

import java.util.function.UnaryOperator;

import com.eminus.settings.lod.LodChoice;
import com.eminus.settings.lod.LodQuality;

public record Settings(
        boolean isIngestionOn,
        LodChoice lodChoice,
        LodQuality customLod,
        int farRenderCells,
        int workerThreadCount,
        DetailDistance detailDistance,
        boolean hasFog,
        boolean hasFade,
        ShaderPackLod shaderPackLod,
        boolean areLodAnimationsOn,
        LodShadows lodShadows) {

    public static final boolean IS_INGESTION_ON_BY_DEFAULT = true;
    public static final LodChoice DEFAULT_LOD_CHOICE = LodChoice.ULTRA;
    public static final LodQuality DEFAULT_CUSTOM_LOD = LodChoice.ULTRA.presetQuality().orElseThrow();
    public static final int DEFAULT_FAR_RENDER_CELLS = 16;
    public static final DetailDistance DEFAULT_DETAIL_DISTANCE = DetailDistance.MEDIUM;
    public static final boolean HAS_FOG_BY_DEFAULT = true;
    public static final boolean HAS_FADE_BY_DEFAULT = true;
    public static final ShaderPackLod DEFAULT_SHADER_PACK_LOD = ShaderPackLod.DEFAULT;
    public static final boolean ARE_LOD_ANIMATIONS_ON_BY_DEFAULT = true;
    public static final LodShadows DEFAULT_LOD_SHADOWS = LodShadows.NEAR;

    public static final int MIN_FAR_RENDER_CELLS = 1;
    public static final int MAX_FAR_RENDER_CELLS = 64;
    public static final int MIN_WORKER_THREAD_COUNT = 1;
    public static final int MAX_WORKER_THREAD_COUNT = 32;

    private static final double CORES_PER_WORKER = 1.5;
    private static final int MAX_DEFAULT_WORKER_THREAD_COUNT = 8;

    public static Settings defaults() {
        return new Settings(
                IS_INGESTION_ON_BY_DEFAULT,
                DEFAULT_LOD_CHOICE,
                DEFAULT_CUSTOM_LOD,
                DEFAULT_FAR_RENDER_CELLS,
                defaultWorkerThreadCount(Runtime.getRuntime().availableProcessors()),
                DEFAULT_DETAIL_DISTANCE,
                HAS_FOG_BY_DEFAULT,
                HAS_FADE_BY_DEFAULT,
                DEFAULT_SHADER_PACK_LOD,
                ARE_LOD_ANIMATIONS_ON_BY_DEFAULT,
                DEFAULT_LOD_SHADOWS);
    }

    public static int defaultWorkerThreadCount(int coreCount) {
        return Math.clamp((int) (coreCount / CORES_PER_WORKER), MIN_WORKER_THREAD_COUNT, MAX_DEFAULT_WORKER_THREAD_COUNT);
    }

    public LodQuality lodQuality() {
        return lodChoice.quality(customLod);
    }

    public Settings withIngestion(boolean isIngestionOn) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withLodChoice(LodChoice value) {
        return new Settings(isIngestionOn, value, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withCustomLod(LodQuality value) {
        return new Settings(isIngestionOn, lodChoice, value, farRenderCells, workerThreadCount, detailDistance, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withEditedLod(UnaryOperator<LodQuality> edit) {
        return withLodChoice(LodChoice.CUSTOM).withCustomLod(edit.apply(lodQuality()));
    }

    public Settings withFarRenderCells(int value) {
        return new Settings(isIngestionOn, lodChoice, customLod, value, workerThreadCount, detailDistance, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withWorkerThreadCount(int value) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, value, detailDistance, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withDetailDistance(DetailDistance value) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, value, hasFog, hasFade,
                shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withFog(boolean hasFog) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog,
                hasFade, shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withFade(boolean hasFade) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog,
                hasFade, shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withShaderPackLod(ShaderPackLod value) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog,
                hasFade, value, areLodAnimationsOn, lodShadows);
    }

    public Settings withLodAnimations(boolean areLodAnimationsOn) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog,
                hasFade, shaderPackLod, areLodAnimationsOn, lodShadows);
    }

    public Settings withLodShadows(LodShadows value) {
        return new Settings(isIngestionOn, lodChoice, customLod, farRenderCells, workerThreadCount, detailDistance, hasFog,
                hasFade, shaderPackLod, areLodAnimationsOn, value);
    }
}
