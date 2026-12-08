package com.eminus.compat.iris;

import java.util.Objects;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.minecraft.client.Minecraft;

import org.jspecify.annotations.Nullable;

public final class IrisFarViews {
    private static final String GAME_DEPTH = "the game's main target carries depth";

    private static @Nullable GpuTextureView depth;
    private static @Nullable GpuTextureView opaqueDepth;
    private static @Nullable GpuTextureView mergedDepth;
    private static @Nullable GpuTextureView mergedOpaqueDepth;

    private IrisFarViews() {
    }

    static void write(GpuTextureView farDepth, GpuTextureView farOpaqueDepth) {
        depth = farDepth;
        opaqueDepth = farOpaqueDepth;
    }

    static void writeMerged(GpuTextureView merged, GpuTextureView mergedOpaque) {
        mergedDepth = merged;
        mergedOpaqueDepth = mergedOpaque;
    }

    static void clear() {
        depth = null;
        opaqueDepth = null;
        mergedDepth = null;
        mergedOpaqueDepth = null;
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

    // Iris refuses to bind a missing or closed view, so a frame with no LOD hands it the game's depth.
    private static GpuTextureView orGameDepth(@Nullable GpuTextureView view) {
        if (view != null && !view.isClosed() && !view.texture().isClosed()) {
            return view;
        }
        return Objects.requireNonNull(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(),
                GAME_DEPTH);
    }
}
