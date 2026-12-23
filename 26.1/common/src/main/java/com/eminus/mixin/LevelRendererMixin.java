package com.eminus.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.InjectionTargets;
import com.eminus.client.frame.GameFrames;
import com.eminus.client.session.ClientSession;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    private static final String PRIORITIZE_CHUNK_UPDATES_OPTION =
            "Lnet/minecraft/client/Options;prioritizeChunkUpdates()Lnet/minecraft/client/OptionInstance;";

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void eminus$captureLevelView(CallbackInfo callback, @Local(argsOnly = true) CameraRenderState cameraState) {
        ClientSession.captureLevelView(cameraState.viewRotationMatrix);
    }

    @ModifyExpressionValue(method = "compileSections", at = @At(value = "INVOKE", target = InjectionTargets.OPTION_GET),
            slice = @Slice(from = @At(value = "INVOKE", target = InjectionTargets.FADE_IN_OPTION),
                    to = @At(value = "INVOKE", target = PRIORITIZE_CHUNK_UPDATES_OPTION)))
    private Object eminus$cancelSectionFadeIn(Object option) {
        return GameFrames.sectionFadeInSeconds((Double) option);
    }
}
