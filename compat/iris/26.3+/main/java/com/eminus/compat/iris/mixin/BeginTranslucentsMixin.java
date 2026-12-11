package com.eminus.compat.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.client.session.ClientSession;
import com.eminus.compat.iris.PackSlot;

@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline")
public class BeginTranslucentsMixin {
    @Inject(method = "beginTranslucents", at = @At("RETURN"))
    private void eminus$drawTranslucentFarLayerBeforeNearTerrain(CallbackInfo callback) {
        ClientSession.drawFarLayerInShaderPack(this, PackSlot.BEFORE_NEAR_TRANSLUCENT);
    }
}
