package com.eminus.compat.iris.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.client.session.ClientSession;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.shadows.ShadowRenderer;

@Mixin(ShadowRenderer.class)
public class ShadowRendererMixin {
    private static final String TERRAIN_DRAWN = "Lnet/irisshaders/iris/uniforms/CapturedRenderingState;getTickDelta()F";
    private static final String COPY_PRE_TRANSLUCENT_DEPTH = "Lnet/irisshaders/iris/shadows/ShadowRenderer;"
            + "copyPreTranslucentDepth(Lnet/irisshaders/iris/mixin/LevelRendererAccessor;)V";
    private static final String RESTORE_PLAYER_PROJECTION =
            "Lnet/irisshaders/iris/gl/IrisRenderSystem;restorePlayerProjection()V";

    @Shadow
    @Final
    private IrisRenderingPipeline pipeline;

    @Shadow
    @Final
    private boolean shouldRenderTranslucent;

    @Inject(method = "renderShadows", at = @At(value = "INVOKE", target = TERRAIN_DRAWN, ordinal = 0))
    private void eminus$drawFarLayerInShadowPass(CallbackInfo callback) {
        pipeline.setPhase(WorldRenderingPhase.TERRAIN_CUTOUT);
        ClientSession.drawFarLayerInShadowPass(ShadowRenderer.MODELVIEW, ShadowRenderer.PROJECTION);
        pipeline.setPhase(WorldRenderingPhase.NONE);
    }

    @Inject(method = "renderShadows", at = @At(value = "INVOKE", target = COPY_PRE_TRANSLUCENT_DEPTH,
            shift = At.Shift.AFTER))
    private void eminus$drawTranslucentFarLayer(CallbackInfo callback) {
        if (shouldRenderTranslucent) {
            ClientSession.drawTranslucentFarLayerInShadowPass();
        }
    }

    @Inject(method = "renderShadows", at = @At(value = "INVOKE", target = RESTORE_PLAYER_PROJECTION))
    private void eminus$drawLodShadowMap(CallbackInfo callback) {
        ClientSession.drawLodShadowMapInShadowPass();
    }
}
