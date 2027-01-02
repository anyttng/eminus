package com.eminus.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.eminus.frame.client.AtmosphericFog;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.fog.environment.FogEnvironment;

@Mixin(FogRenderer.class)
public class FogRendererMixin {
    private static final String SETUP_FOG = "Lnet/minecraft/client/renderer/fog/environment/FogEnvironment;setupFog("
            + "Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;"
            + "Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V";

    @WrapOperation(method = "setupFog", at = @At(value = "INVOKE", target = SETUP_FOG))
    private void eminus$adaptAtmosphericFog(FogEnvironment environment, FogData fog, Camera camera, ClientLevel level,
            float renderDistance, DeltaTracker deltaTracker, Operation<Void> original) {
        AtmosphericFog.forget();
        original.call(environment, fog, camera, level, renderDistance, deltaTracker);
        if (environment instanceof AtmosphericFogEnvironment) {
            AtmosphericFog.adapt(fog, camera);
        }
    }
}
