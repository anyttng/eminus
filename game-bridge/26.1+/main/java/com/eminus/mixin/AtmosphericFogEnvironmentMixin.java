package com.eminus.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

import com.eminus.client.frame.GameFrames;
import com.eminus.client.frame.GameOwnFog;
import com.eminus.client.session.ClientSession;
import com.eminus.render.far.CompositeFog;
import com.eminus.settings.SettingsService;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;

@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogEnvironmentMixin {
    private static final String FOG_END_DISTANCE = "Lnet/minecraft/world/attribute/EnvironmentAttributes;"
            + "FOG_END_DISTANCE:Lnet/minecraft/world/attribute/EnvironmentAttribute;";
    private static final String FLOAT_VALUE = "Ljava/lang/Float;floatValue()F";

    @ModifyExpressionValue(method = "setupFog", at = @At(value = "INVOKE", target = FLOAT_VALUE, ordinal = 0),
            slice = @Slice(from = @At(value = "FIELD", target = FOG_END_DISTANCE)))
    private float eminus$adaptFogEnd(float environmentalEnd, @Local(argsOnly = true) FogData fog,
            @Local(argsOnly = true) Camera camera) {
        if (GameFrames.isBossFog()) {
            return environmentalEnd;
        }

        float weight = ClientSession.fogAdaptWeight(environmentalEnd, camera.position().y);
        if (weight == 0.0F) {
            return environmentalEnd;
        }

        return GameOwnFog.isReplacedByMod(camera.attributeProbe())
                ? CompositeFog.adaptedEnd(environmentalEnd, weight, SettingsService.get().getSettings().farRenderCells())
                : GameFrames.adaptFog(fog, environmentalEnd, weight);
    }
}
