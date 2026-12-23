package com.eminus.mixin;

import java.util.Optional;
import java.util.OptionalDouble;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.client.session.ClientSession;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import org.jspecify.annotations.Nullable;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    private static final String MAIN_PASS = "lambda$addMainPass$0";
    private static final String CLASSIC_TRANSPARENCY =
            "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency("
                    + "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;"
                    + "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;"
                    + "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"
                    + "Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V";
    private static final String OIT = "Lnet/minecraft/client/renderer/LevelRenderer;executeOit("
            + "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;"
            + "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Z)V";
    private static final String OUTLINE = "Lnet/minecraft/client/renderer/LevelRenderer;executeOutline("
            + "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V";
    private static final String DEFERRED = "classicTransparencyDeferred";
    private static final String DEFERRED_FOG = "classicTransparencyFogTextures";
    private static final String DEFERRED_WATER_MASK = "classicTransparencyWaterMask";
    private static final String TRANSLUCENT_PASS_LABEL = "eminus-translucent-after-far";
    private static final String WATER_MASK_SAMPLER = "WaterMaskSampler";

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Shadow
    private void executeClassicTransparency(ChunkSectionsToRender chunkSectionsToRender,
            ChunkSectionsToRender.@Nullable ImprovedFogTextures improvedFogTextures,
            FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, boolean hasWaterMask) {
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void eminus$captureLevelView(CallbackInfo callback, @Local(argsOnly = true) CameraRenderState cameraState) {
        ClientSession.captureLevelView(cameraState.viewRotationMatrix);
    }

    @WrapOperation(method = MAIN_PASS, at = @At(value = "INVOKE", target = CLASSIC_TRANSPARENCY))
    private void eminus$deferClassicTransparency(LevelRenderer renderer, ChunkSectionsToRender chunkSectionsToRender,
            ChunkSectionsToRender.@Nullable ImprovedFogTextures improvedFogTextures,
            FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, boolean hasWaterMask,
            Operation<Void> original, @Share(DEFERRED) LocalBooleanRef deferred,
            @Share(DEFERRED_FOG) LocalRef<ChunkSectionsToRender.@Nullable ImprovedFogTextures> deferredFog,
            @Share(DEFERRED_WATER_MASK) LocalBooleanRef deferredWaterMask) {
        if (!ClientSession.isDrawingInOwnTarget()) {
            original.call(renderer, chunkSectionsToRender, improvedFogTextures, featureFrame, renderPass, hasWaterMask);
            return;
        }

        deferred.set(true);
        deferredFog.set(improvedFogTextures);
        deferredWaterMask.set(hasWaterMask);
    }

    @Inject(method = MAIN_PASS, at = @At(value = "INVOKE", target = OIT))
    private void eminus$drawFarLayerBeforeOit(CallbackInfo callback) {
        ClientSession.drawFarLayer();
    }

    @Inject(method = MAIN_PASS, at = @At(value = "INVOKE", target = OUTLINE))
    private void eminus$drawFarLayerBeforeClassicTransparency(CallbackInfo callback,
            @Local ChunkSectionsToRender chunkSectionsToRender, @Local FeatureRenderDispatcher.PreparedFrame featureFrame,
            @Local RenderTarget mainTarget, @Share(DEFERRED) LocalBooleanRef deferred,
            @Share(DEFERRED_FOG) LocalRef<ChunkSectionsToRender.@Nullable ImprovedFogTextures> deferredFog,
            @Share(DEFERRED_WATER_MASK) LocalBooleanRef deferredWaterMask) {
        if (!deferred.get()) {
            return;
        }

        ClientSession.drawFarLayer();
        try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> TRANSLUCENT_PASS_LABEL, RenderPassLayouts.COLOR_DEPTH, mainTarget.getColorTextureView(),
                Optional.empty(), mainTarget.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform(WATER_MASK_SAMPLER, targets.waterMask.get().getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            executeClassicTransparency(chunkSectionsToRender, deferredFog.get(), featureFrame, renderPass,
                    deferredWaterMask.get());
        }
    }
}
