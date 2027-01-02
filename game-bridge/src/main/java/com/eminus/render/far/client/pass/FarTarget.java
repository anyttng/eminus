package com.eminus.render.far.client.pass;

import java.util.EnumSet;
import java.util.Set;

import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;

import org.jspecify.annotations.Nullable;

public final class FarTarget implements AutoCloseable {
    private static final String COLOR_LABEL = "eminus-far-color";
    private static final String DEPTH_LABEL = "eminus-far-depth";
    private static final String OPAQUE_DEPTH_LABEL = "eminus-far-opaque-depth";
    private static final String FRONT_DEPTH_LABEL = "eminus-far-front-depth";
    private static final String SECOND_DEPTH_LABEL = "eminus-far-second-depth";
    private static final String OCCLUDER_DEPTH_LABEL = "eminus-far-occluder-depth";
    private static final String MERGED_OPAQUE_DEPTH_LABEL = "eminus-merged-opaque-depth";
    private static final String MERGED_DEPTH_LABEL = "eminus-merged-depth";
    private static final String SCREEN_PROBE_LABEL = "eminus-screen-probe";
    public static final Format COLOR_FORMAT = Format.RGBA8_UNORM;
    public static final int SCREEN_PROBE_TEXELS = 8;
    private static final Set<TextureUsage> USAGE = EnumSet.of(TextureUsage.ATTACHMENT, TextureUsage.SAMPLED);
    private static final Set<TextureUsage> DEPTH_USAGE = EnumSet.of(TextureUsage.ATTACHMENT, TextureUsage.SAMPLED,
            TextureUsage.COPY_SRC);
    private static final Set<TextureUsage> DEPTH_COPY_USAGE = EnumSet.of(TextureUsage.ATTACHMENT, TextureUsage.SAMPLED,
            TextureUsage.COPY_DST);
    private static final int MIP_COUNT = 1;
    private static final int SCREEN_PROBE_ROWS = 1;

    private final Gpu gpu;
    private final Format depthFormat;

    private Texture color;
    private Texture depth;
    private Texture frontDepth;
    private Texture secondDepth;
    private @Nullable Texture opaqueDepth;
    private @Nullable Texture occluderDepth;
    private @Nullable Texture mergedOpaqueDepth;
    private @Nullable Texture mergedDepth;
    private @Nullable Texture screenProbe;

    private FarTarget(Gpu gpu, Format depthFormat, int widthPixels, int heightPixels) {
        this.gpu = gpu;
        this.depthFormat = depthFormat;
        allocate(widthPixels, heightPixels);
    }

    public static FarTarget create(Gpu gpu, Format depthFormat, int widthPixels, int heightPixels) {
        gpu.assertRenderThread();
        return new FarTarget(gpu, depthFormat, widthPixels, heightPixels);
    }

    public int getWidthPixels() {
        return color.getWidthTexels();
    }

    public int getHeightPixels() {
        return color.getHeightTexels();
    }

    public Texture getColor() {
        return color;
    }

    public Texture getDepth() {
        return depth;
    }

    public Texture getFrontDepth() {
        return frontDepth;
    }

    public Texture getSecondDepth() {
        return secondDepth;
    }

    public Texture opaqueDepth() {
        if (opaqueDepth == null) {
            opaqueDepth = gpu.texture(OPAQUE_DEPTH_LABEL, DEPTH_COPY_USAGE, depthFormat, getWidthPixels(), getHeightPixels(), MIP_COUNT);
        }
        return opaqueDepth;
    }

    public Texture occluderDepth() {
        if (occluderDepth == null) {
            occluderDepth = gpu.texture(OCCLUDER_DEPTH_LABEL, DEPTH_USAGE, depthFormat, getWidthPixels(), getHeightPixels(), MIP_COUNT);
        }
        return occluderDepth;
    }

    public Texture mergedOpaqueDepth() {
        if (mergedOpaqueDepth == null) {
            mergedOpaqueDepth = gpu.texture(MERGED_OPAQUE_DEPTH_LABEL, USAGE, MergedDepthPass.FORMAT, getWidthPixels(),
                    getHeightPixels(), MIP_COUNT);
        }
        return mergedOpaqueDepth;
    }

    public Texture mergedDepth() {
        if (mergedDepth == null) {
            mergedDepth = gpu.texture(MERGED_DEPTH_LABEL, USAGE, MergedDepthPass.FORMAT, getWidthPixels(), getHeightPixels(), MIP_COUNT);
        }
        return mergedDepth;
    }

    public Texture screenProbe() {
        if (screenProbe == null) {
            screenProbe = gpu.texture(SCREEN_PROBE_LABEL, DEPTH_COPY_USAGE, depthFormat, SCREEN_PROBE_TEXELS, SCREEN_PROBE_ROWS, MIP_COUNT);
        }
        return screenProbe;
    }

    public void resize(int widthPixels, int heightPixels) {
        gpu.assertRenderThread();
        if (widthPixels == getWidthPixels() && heightPixels == getHeightPixels()) {
            return;
        }

        free();
        allocate(widthPixels, heightPixels);
    }

    @Override
    public void close() {
        free();
    }

    private void allocate(int widthPixels, int heightPixels) {
        color = gpu.texture(COLOR_LABEL, USAGE, COLOR_FORMAT, widthPixels, heightPixels, MIP_COUNT);
        depth = gpu.texture(DEPTH_LABEL, DEPTH_USAGE, depthFormat, widthPixels, heightPixels, MIP_COUNT);
        frontDepth = gpu.texture(FRONT_DEPTH_LABEL, USAGE, depthFormat, widthPixels, heightPixels, MIP_COUNT);
        secondDepth = gpu.texture(SECOND_DEPTH_LABEL, DEPTH_COPY_USAGE, depthFormat, widthPixels, heightPixels, MIP_COUNT);
    }

    private void free() {
        color.close();
        depth.close();
        frontDepth.close();
        secondDepth.close();
        if (opaqueDepth != null) {
            opaqueDepth.close();
            opaqueDepth = null;
        }
        if (occluderDepth != null) {
            occluderDepth.close();
            occluderDepth = null;
        }
        if (mergedOpaqueDepth != null) {
            mergedOpaqueDepth.close();
            mergedOpaqueDepth = null;
        }
        if (mergedDepth != null) {
            mergedDepth.close();
            mergedDepth = null;
        }
        if (screenProbe != null) {
            screenProbe.close();
            screenProbe = null;
        }
    }
}
