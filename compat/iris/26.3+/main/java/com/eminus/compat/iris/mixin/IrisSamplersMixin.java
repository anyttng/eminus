package com.eminus.compat.iris.mixin;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.compat.iris.source.PackContract;
import com.eminus.compat.iris.state.IrisFarViews;

import com.google.common.collect.ImmutableSet;

import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.samplers.IrisSamplers;
import net.irisshaders.iris.targets.RenderTargetMipmapState;
import net.irisshaders.iris.targets.RenderTargets;

@Mixin(IrisSamplers.class)
public class IrisSamplersMixin {
    private static final String RENDER_TARGET_SAMPLERS = "addRenderTargetSamplers(Lnet/irisshaders/iris/gl/sampler/"
            + "SamplerHolder;Ljava/util/function/Supplier;Lnet/irisshaders/iris/targets/RenderTargets;Z"
            + "Lnet/irisshaders/iris/pipeline/WorldRenderingPipeline;"
            + "Lnet/irisshaders/iris/targets/RenderTargetMipmapState;)V";
    private static final String WORLD_DEPTH_SAMPLERS = "addWorldDepthSamplers(Lnet/irisshaders/iris/gl/sampler/"
            + "SamplerHolder;Lnet/irisshaders/iris/targets/RenderTargets;)V";
    private static final String COMPOSITE_SAMPLERS = "addCompositeSamplers(Lnet/irisshaders/iris/gl/sampler/"
            + "SamplerHolder;Lnet/irisshaders/iris/targets/RenderTargets;)V";
    private static final String ADD_DEPTH_SAMPLER = "Lnet/irisshaders/iris/gl/sampler/SamplerHolder;"
            + "addTextureSampler(Lnet/irisshaders/iris/gl/sampler/SamplerHolder$TextureBinding;Z"
            + "[Ljava/lang/String;)Z";
    private static final int NAMES = 2;
    private static final boolean IS_DEFAULT_SAMPLER = false;

    @Inject(method = RENDER_TARGET_SAMPLERS, at = @At("RETURN"))
    private static void eminus$addFarDepth(SamplerHolder samplers, Supplier<ImmutableSet<Integer>> flipped,
            RenderTargets targets, boolean fullscreenPass, WorldRenderingPipeline pipeline,
            RenderTargetMipmapState mipmaps, CallbackInfo callback) {
        samplers.addTextureSampler(IrisFarViews.binding(PackContract.DEPTH_SAMPLER, IrisFarViews::getDepth),
                IS_DEFAULT_SAMPLER, PackContract.DEPTH_SAMPLER, PackContract.VIEW_FAR_DEPTH);
        samplers.addTextureSampler(
                IrisFarViews.binding(PackContract.OPAQUE_DEPTH_SAMPLER, IrisFarViews::getOpaqueDepth),
                IS_DEFAULT_SAMPLER, PackContract.OPAQUE_DEPTH_SAMPLER, PackContract.VIEW_FAR_OPAQUE_DEPTH);
        samplers.addTextureSampler(
                IrisFarViews.binding(PackContract.MERGED_DEPTH_SAMPLER, IrisFarViews::getMergedDepth),
                IS_DEFAULT_SAMPLER, PackContract.MERGED_DEPTH_SAMPLER);
        samplers.addTextureSampler(
                IrisFarViews.binding(PackContract.MERGED_OPAQUE_DEPTH_SAMPLER, IrisFarViews::getMergedOpaqueDepth),
                IS_DEFAULT_SAMPLER, PackContract.MERGED_OPAQUE_DEPTH_SAMPLER);
        samplers.addTextureSampler(IrisFarViews.binding(PackContract.LOD_SHADOW_SAMPLER, IrisFarViews::getLodShadow),
                IS_DEFAULT_SAMPLER, PackContract.LOD_SHADOW_SAMPLER, PackContract.LOD_SHADOW_LOOKUP_SAMPLER);
        samplers.addTextureSampler(
                IrisFarViews.binding(PackContract.LOD_SHADOW_WIDE_SAMPLER, IrisFarViews::getWideLodShadow),
                IS_DEFAULT_SAMPLER, PackContract.LOD_SHADOW_WIDE_SAMPLER, PackContract.LOD_SHADOW_LOOKUP_WIDE_SAMPLER);
    }

    @ModifyArg(method = { WORLD_DEPTH_SAMPLERS, COMPOSITE_SAMPLERS },
            at = @At(value = "INVOKE", target = ADD_DEPTH_SAMPLER), index = NAMES)
    private static String[] eminus$nameNearDepthForViewPosition(String[] names) {
        List<String> named = Arrays.asList(names);
        if (named.contains(PackContract.NEAR_DEPTH)) {
            return eminus$with(names, PackContract.VIEW_NEAR_DEPTH);
        }
        if (named.contains(PackContract.NEAR_OPAQUE_DEPTH)) {
            return eminus$with(names, PackContract.VIEW_NEAR_OPAQUE_DEPTH);
        }
        return names;
    }

    @Unique
    private static String[] eminus$with(String[] names, String alias) {
        String[] extended = Arrays.copyOf(names, names.length + 1);
        extended[names.length] = alias;
        return extended;
    }
}
