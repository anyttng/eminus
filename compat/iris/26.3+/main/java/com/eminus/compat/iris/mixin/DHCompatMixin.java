package com.eminus.compat.iris.mixin;

import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.compat.iris.dh.DistantHorizonsPack;
import com.eminus.compat.iris.state.IrisFarState;
import com.eminus.compat.iris.state.IrisFarViews;
import com.eminus.compat.iris.state.PackHeap;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

import org.joml.Matrix4f;

@Mixin(targets = "net.irisshaders.iris.compat.dh.DHCompat")
public class DHCompatMixin {
    private static final String DEPTH_SAMPLERS = "addDepthSamplers(Lnet/irisshaders/iris/gl/sampler/SamplerHolder;"
            + "Ljava/util/function/Supplier;)V";
    private static final String DEPTH_SAMPLER = "dhDepthTex";
    private static final String DEPTH_SAMPLER_ALIAS = "dhDepthTex0";
    private static final String OPAQUE_DEPTH_SAMPLER = "dhDepthTex1";
    private static final boolean IS_DEFAULT_SAMPLER = false;

    @Inject(method = "<init>(Lnet/irisshaders/iris/pipeline/WorldRenderingPipeline;Z)V", at = @At("RETURN"))
    private void eminus$registerPackHeapKeys(WorldRenderingPipeline pipeline, boolean isDhShadowRendered,
            CallbackInfo callback) {
        if (pipeline instanceof IrisRenderingPipeline iris) {
            PackHeap.registerKeys(iris);
        }
    }

    @ModifyReturnValue(method = "getRenderDistance()I", at = @At("RETURN"))
    private static int eminus$reachFarLayer(int chunks) {
        return IrisShaderPack.shadowReachChunks(chunks);
    }

    @ModifyReturnValue(method = "getProjection()Lorg/joml/Matrix4f;", at = @At("RETURN"))
    private static Matrix4f eminus$farProjection(Matrix4f projection) {
        return IrisFarState.isDistantHorizons() ? new Matrix4f(IrisFarState.getProjection()) : projection;
    }

    @ModifyReturnValue(method = "getNearPlane()F", at = @At("RETURN"))
    private static float eminus$farNearPlane(float plane) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getNearPlaneBlocks() : plane;
    }

    @ModifyReturnValue(method = "getFarPlane()F", at = @At("RETURN"))
    private static float eminus$farFarPlane(float plane) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getFarPlaneBlocks() : plane;
    }

    @Inject(method = DEPTH_SAMPLERS, at = @At("RETURN"))
    private static void eminus$addFarDepth(SamplerHolder samplers, Supplier<?> compat, CallbackInfo callback) {
        if (!(Iris.getCurrentPack().orElse(null) instanceof DistantHorizonsPack pack)
                || !pack.eminus$isDistantHorizons()) {
            return;
        }

        samplers.addTextureSampler(IrisFarViews.binding(DEPTH_SAMPLER, IrisFarViews::getDepth), IS_DEFAULT_SAMPLER,
                DEPTH_SAMPLER, DEPTH_SAMPLER_ALIAS);
        samplers.addTextureSampler(IrisFarViews.binding(OPAQUE_DEPTH_SAMPLER, IrisFarViews::getOpaqueDepth),
                IS_DEFAULT_SAMPLER, OPAQUE_DEPTH_SAMPLER);
    }
}
