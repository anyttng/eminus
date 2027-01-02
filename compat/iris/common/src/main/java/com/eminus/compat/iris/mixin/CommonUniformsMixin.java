package com.eminus.compat.iris.mixin;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.eminus.compat.iris.source.PackContract;
import com.eminus.compat.iris.state.IrisFarState;
import com.eminus.compat.iris.state.PackLodShadowView;
import com.eminus.render.far.shadow.WideShadowMaps;

import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.uniforms.FrameUpdateNotifier;

@Mixin(CommonUniforms.class)
public class CommonUniformsMixin {
    @Inject(method = "generalCommonUniforms", at = @At("RETURN"))
    private static void eminus$addFarUniforms(UniformHolder uniforms, FrameUpdateNotifier updateNotifier,
            PackDirectives directives, CallbackInfo callback) {
        uniforms.uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.PROJECTION, IrisFarState::getProjection)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.PROJECTION_INVERSE,
                        IrisFarState::getProjectionInverse)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.PREVIOUS_PROJECTION,
                        IrisFarState::getPreviousProjection)
                .uniform1i(UniformUpdateFrequency.PER_FRAME, PackContract.RENDER_DISTANCE,
                        IrisFarState::getRenderDistanceBlocks)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.VIEW_NEAR_PROJECTION_INVERSE,
                        () -> CapturedRenderingState.INSTANCE.getGbufferProjection().invert(new Matrix4f()))
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.VIEW_FAR_PROJECTION_INVERSE,
                        IrisFarState::getProjectionInverse)
                .uniform1i(UniformUpdateFrequency.PER_FRAME, PackContract.VIEW_FAR_DISTANCE,
                        IrisFarState::getRenderDistanceBlocks)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.MERGED_PROJECTION,
                        IrisFarState::getMergedProjection)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.MERGED_PROJECTION_INVERSE,
                        IrisFarState::getMergedProjectionInverse)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.MERGED_PREVIOUS_PROJECTION,
                        IrisFarState::getMergedPreviousProjection)
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_MODEL_VIEW,
                        () -> PackLodShadowView.snappedView(directives))
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_PROJECTION,
                        () -> PackLodShadowView.packRangeProjection(directives))
                .uniform1i(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_DISTANCE,
                        () -> PackLodShadowView.distanceBlocks(directives))
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_LOOKUP_MODEL_VIEW,
                        () -> PackLodShadowView.snappedView(directives))
                .uniformMatrix(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_LOOKUP_PROJECTION,
                        () -> PackLodShadowView.packRangeProjection(directives))
                .uniform1i(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_LOOKUP_DISTANCE,
                        () -> PackLodShadowView.distanceBlocks(directives))
                .uniform1i(UniformUpdateFrequency.PER_FRAME, PackContract.LOD_SHADOW_REACH,
                        () -> PackLodShadowView.reachBlocks(directives));
        eminus$addWideLodShadows(uniforms, directives, PackContract.LOD_SHADOW_WIDE_COUNT,
                PackContract.LOD_SHADOW_WIDE_MODEL_VIEW, PackContract.LOD_SHADOW_WIDE_PROJECTION);
        eminus$addWideLodShadows(uniforms, directives, PackContract.LOD_SHADOW_LOOKUP_WIDE_COUNT,
                PackContract.LOD_SHADOW_LOOKUP_WIDE_MODEL_VIEW, PackContract.LOD_SHADOW_LOOKUP_WIDE_PROJECTION);
    }

    @Unique
    private static void eminus$addWideLodShadows(UniformHolder uniforms, PackDirectives directives, String count,
            String modelView, String projection) {
        uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, count, () -> PackLodShadowView.wideCount(directives));
        for (int index = 0; index < WideShadowMaps.MAX_COUNT; index++) {
            int map = index;
            uniforms.uniformMatrix(UniformUpdateFrequency.PER_FRAME, modelView + map,
                            () -> PackLodShadowView.wideView(directives, map))
                    .uniformMatrix(UniformUpdateFrequency.PER_FRAME, projection + map,
                            () -> PackLodShadowView.wideProjection(directives, map));
        }
    }
}
