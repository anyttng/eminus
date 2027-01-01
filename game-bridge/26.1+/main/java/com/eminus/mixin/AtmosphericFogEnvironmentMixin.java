package com.eminus.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.client.frame.AtmosphericFog;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;

@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogEnvironmentMixin {
    private static final String FOG_END_DISTANCE = "Lnet/minecraft/world/attribute/EnvironmentAttributes;"
            + "FOG_END_DISTANCE:Lnet/minecraft/world/attribute/EnvironmentAttribute;";
    private static final String FLOAT_VALUE = "Ljava/lang/Float;floatValue()F";
    private static final String SHOULD_CREATE_WORLD_FOG = "Lnet/minecraft/client/gui/components/BossHealthOverlay;"
            + "shouldCreateWorldFog()Z";

    @ModifyExpressionValue(method = "setupFog", at = @At(value = "INVOKE", target = FLOAT_VALUE, ordinal = 0),
            slice = @Slice(from = @At(value = "FIELD", target = FOG_END_DISTANCE)))
    private float eminus$captureAttributeEnd(float environmentalEnd) {
        AtmosphericFog.captureAttributeEnd(environmentalEnd);
        return environmentalEnd;
    }

    @Inject(method = "setupFog", at = @At(value = "INVOKE", target = SHOULD_CREATE_WORLD_FOG))
    private void eminus$captureGamePair(CallbackInfo callback, @Local(argsOnly = true) FogData fog) {
        AtmosphericFog.captureGamePair(fog);
    }
}
