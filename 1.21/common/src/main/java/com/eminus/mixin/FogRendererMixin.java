package com.eminus.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.client.frame.GameFrames;
import com.eminus.client.session.ClientSession;

import com.llamalad7.mixinextras.expression.Definition;
import com.llamalad7.mixinextras.expression.Expression;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static final String EXPRESSION = "MIXINEXTRAS:EXPRESSION";
    private static final String FOG_START = "Lnet/minecraft/client/renderer/FogRenderer$FogData;start:F";
    private static final String FOG_END = "Lnet/minecraft/client/renderer/FogRenderer$FogData;end:F";
    private static final String SET_FOG_SHAPE = "Lcom/mojang/blaze3d/systems/RenderSystem;"
            + "setShaderFogShape(Lcom/mojang/blaze3d/shaders/FogShape;)V";

    @Inject(method = "setupFog", at = @At("HEAD"))
    private static void eminus$clearFogBranch(Camera camera, FogRenderer.FogMode mode, float renderDistance,
            boolean foggy, float partialTick, CallbackInfo callback) {
        GameFrames.clearFogBranch();
    }

    @Inject(method = "setupFog", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(FFF)F"))
    private static void eminus$markRenderDistanceFog(Camera camera, FogRenderer.FogMode mode, float renderDistance,
            boolean foggy, float partialTick, CallbackInfo callback) {
        GameFrames.markRenderDistanceFog();
    }

    @Inject(method = "setupFog", at = @At(value = "INVOKE", target = SET_FOG_SHAPE))
    private static void eminus$captureGameFog(Camera camera, FogRenderer.FogMode mode, float renderDistance,
            boolean foggy, float partialTick, CallbackInfo callback) {
        GameFrames.captureGameFog();
    }

    @Definition(id = "start", field = FOG_START)
    @Expression("?.start = @(? * ?)")
    @ModifyExpressionValue(method = "setupFog", at = @At(EXPRESSION))
    private static float eminus$captureDimensionFogStart(float start) {
        GameFrames.captureDimensionFogStart(start);
        return start;
    }

    @Definition(id = "end", field = FOG_END)
    @Definition(id = "min", method = "Ljava/lang/Math;min(FF)F")
    @Expression("?.end = @(min(?, ?) * ?)")
    @ModifyExpressionValue(method = "setupFog", at = @At(EXPRESSION))
    private static float eminus$adaptDimensionFogEnd(float end, @Local(argsOnly = true) Camera camera,
            @Local(argsOnly = true) FogRenderer.FogMode mode) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || GameFrames.isBossFog()) {
            return end;
        }

        float weight = ClientSession.fogAdaptWeight(end, camera.getPosition().y);
        return weight > 0.0F ? GameFrames.adaptFog(end, weight) : end;
    }

    @Definition(id = "start", field = FOG_START)
    @Expression("?.start")
    @ModifyExpressionValue(method = "setupFog", at = @At(EXPRESSION))
    private static float eminus$adaptFogStart(float start) {
        return GameFrames.adaptFogStart(start);
    }
}
