package com.eminus.compat.iris;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.ToIntFunction;

import com.eminus.Eminus;
import com.eminus.client.render.far.AlphaCuts;
import com.eminus.client.render.far.FarRenderer;
import com.eminus.client.session.ClientSession;
import com.eminus.settings.Settings;
import com.eminus.settings.SettingsService;
import com.eminus.settings.ShaderPackLod;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;

import net.minecraft.world.level.block.state.BlockState;

import it.unimi.dsi.fastutil.ints.IntSet;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class IrisShaderPack {
    private static final boolean IS_IRIS_PRESENT = IrisMixinPlugin.isIrisPresent();
    public static final String SHADOW_OFF_PROPERTY = "eminus.shadow.off";
    public static final String SHADOW_TRANSLUCENT_OFF_PROPERTY = "eminus.shadow.translucent.off";

    private static final String SHADOW_CALLBACK = "registerShadowRenderCallback";

    private static boolean isListening;
    private static @Nullable ShaderPackLod packReadWith;
    private static @Nullable Boolean isBuiltWithAnimations;

    public static boolean isInstalled() {
        return IS_IRIS_PRESENT;
    }

    public static boolean isDistantHorizonsChosen() {
        packReadWith = SettingsService.isSet() ? SettingsService.get().getSettings().shaderPackLod()
                : Settings.DEFAULT_SHADER_PACK_LOD;
        return packReadWith == ShaderPackLod.DISTANT_HORIZONS;
    }

    static boolean areLodAnimationsChosen() {
        isBuiltWithAnimations = areLodAnimationsOn();
        return isBuiltWithAnimations;
    }

    private static boolean areLodAnimationsOn() {
        return SettingsService.isSet() ? SettingsService.get().getSettings().areLodAnimationsOn()
                : Settings.ARE_LOD_ANIMATIONS_ON_BY_DEFAULT;
    }

    public static void settingsChanged(Settings updated) {
        if (!IS_IRIS_PRESENT) {
            return;
        }

        if ((packReadWith != null && updated.shaderPackLod() != packReadWith)
                || (isBuiltWithAnimations != null && updated.areLodAnimationsOn() != isBuiltWithAnimations)) {
            Api.reloadPack();
        }
    }

    public static boolean isInUse() {
        return IS_IRIS_PRESENT && Api.isInUse();
    }

    public static boolean isRenderingShadowPass() {
        return IS_IRIS_PRESENT && Api.isRenderingShadowPass();
    }

    public static @Nullable ToIntFunction<BlockState> packIds(@Nullable ToIntFunction<BlockState> rendered) {
        return IS_IRIS_PRESENT ? PackLayer.packIds(rendered) : null;
    }

    public static IntSet movedIds() {
        return IS_IRIS_PRESENT && areLodAnimationsOn() ? PackLayer.movedIds() : IntSet.of();
    }

    public static AlphaCuts overFrameCuts() {
        return IS_IRIS_PRESENT ? PackLayer.overFrameCuts() : AlphaCuts.OWN;
    }

    public static boolean tryPreparePackPath(FarRenderer renderer) {
        return IS_IRIS_PRESENT && PackLayer.tryPrepareFor(renderer);
    }

    public static boolean isDrawingThroughDhPrograms() {
        return IS_IRIS_PRESENT && PackLayer.isDrawingThroughDhPrograms();
    }

    public static void drawInPack(FarRenderer renderer, Object pipeline, PackSlot slot) {
        PackLayer.draw(renderer, pipeline, slot);
    }

    public static void pipelineDestroyed(Object pipeline) {
        PackLayer.destroyed(pipeline);
    }

    public static void listenToShadowPass() {
        if (IS_IRIS_PRESENT && !isListening) {
            isListening = true;
            Api.listenToShadowPass();
        }
    }

    public static void drawShadow(FarRenderer renderer, Matrix4fc shadowView, Matrix4fc shadowProjection) {
        PackLayer.drawShadow(renderer, shadowView, shadowProjection);
    }

    public static void drawShadowTranslucent(FarRenderer renderer) {
        PackLayer.drawShadowTranslucent(renderer);
    }

    public static int shadowReachChunks(int irisChunks) {
        return PackLayer.shadowReachChunks(irisChunks);
    }

    public static void rendererStopped() {
        if (IS_IRIS_PRESENT) {
            PackLayer.rendererStopped();
        }
    }

    // Holds the only reference to Iris's classes, so this class loads without Iris installed.
    private static final class Api {
        static boolean isInUse() {
            return IrisApi.getInstance().isShaderPackInUse();
        }

        static boolean isRenderingShadowPass() {
            return IrisApi.getInstance().isRenderingShadowPass();
        }

        static void reloadPack() {
            try {
                Iris.reload();
                Eminus.LOGGER.info("Shader pack reloaded: LOD under shader packs or LOD animations changed");
            } catch (IOException unreadable) {
                Eminus.LOGGER.error("Shader pack could not be reloaded: {}", unreadable.toString());
            }
        }

        static void listenToShadowPass() {
            if (Arrays.stream(IrisApi.class.getMethods())
                    .noneMatch(method -> method.getName().equals(SHADOW_CALLBACK))) {
                Eminus.LOGGER.info("Iris offers no shadow-pass callback: the far layer casts no shadow in a pack");
                return;
            }
            ShadowCallback.register();
        }
    }

    // Names IrisShadowRenderCallback, which an Iris without the method lacks, so it loads only after the check.
    private static final class ShadowCallback {
        static void register() {
            IrisApi.getInstance().registerShadowRenderCallback((shadowView, shadowProjection, cameraX, cameraY,
                    cameraZ, tickDelta) -> ClientSession.drawFarLayerInShadowPass(shadowView, shadowProjection));
        }
    }

    private IrisShaderPack() {
    }
}
