package com.eminus.compat.iris.state;

import java.util.Objects;
import java.util.function.Supplier;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

public final class IrisFarViews {
    private static final String GAME_DEPTH = "the game's main target carries depth";

    private static @Nullable GpuTextureView depth;
    private static @Nullable GpuTextureView opaqueDepth;
    private static @Nullable GpuTextureView mergedDepth;
    private static @Nullable GpuTextureView mergedOpaqueDepth;
    private static @Nullable GpuTextureView lodShadow;
    private static @Nullable GpuTextureView wideLodShadow;

    private IrisFarViews() {
    }

    public static void write(GpuTextureView farDepth, GpuTextureView farOpaqueDepth) {
        depth = farDepth;
        opaqueDepth = farOpaqueDepth;
    }

    public static void writeMerged(GpuTextureView merged, GpuTextureView mergedOpaque) {
        mergedDepth = merged;
        mergedOpaqueDepth = mergedOpaque;
    }

    public static void writeLodShadow(GpuTextureView lodShadowDepth, @Nullable GpuTextureView wideLodShadowDepth) {
        lodShadow = lodShadowDepth;
        wideLodShadow = wideLodShadowDepth;
    }

    public static void clear() {
        depth = null;
        opaqueDepth = null;
        mergedDepth = null;
        mergedOpaqueDepth = null;
        lodShadow = null;
        wideLodShadow = null;
    }

    public static SamplerHolder.TextureBinding binding(String key, Supplier<GpuTextureView> view) {
        return new SamplerHolder.TextureBinding(key, view, () -> GlSampler.NEAREST);
    }

    public static GpuTextureView getDepth() {
        return orGameDepth(depth);
    }

    public static GpuTextureView getOpaqueDepth() {
        return orGameDepth(opaqueDepth);
    }

    public static GpuTextureView getMergedDepth() {
        return orGameDepth(mergedDepth);
    }

    public static GpuTextureView getMergedOpaqueDepth() {
        return orGameDepth(mergedOpaqueDepth);
    }

    public static GpuTextureView getLodShadow() {
        return orGameDepth(lodShadow);
    }

    public static GpuTextureView getWideLodShadow() {
        return orGameDepth(wideLodShadow);
    }

    // Iris refuses to bind a missing or closed view, so a frame with no LOD hands it the game's depth.
    private static GpuTextureView orGameDepth(@Nullable GpuTextureView view) {
        if (view != null && !view.isClosed() && !view.texture().isClosed()) {
            return view;
        }
        return Objects.requireNonNull(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(),
                GAME_DEPTH);
    }
}
