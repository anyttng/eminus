package com.eminus.compat.iris.state;

import com.eminus.gpu.Format;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.render.far.client.pass.PackBindings;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.samplers.PackSamplers;
import net.irisshaders.iris.samplers.SamplerHeapLayout;

import org.jspecify.annotations.Nullable;

public final class PackHeap {
    public static final String LIGHTMAP_KEY = key("lightmap");

    private static final String KEY_PREFIX = "eminus/";
    private static final boolean IS_DRAW = true;

    private PackHeap() {
    }

    public static void registerKeys(IrisRenderingPipeline pipeline) {
        PackSamplers samplers = pipeline.getPackSamplers();
        for (Binding binding : PackBindings.ALL) {
            SamplerHeapLayout.Type type = heapType(binding);
            if (type != null) {
                samplers.register(type, key(binding.name()), IS_DRAW);
            }
        }
        samplers.register(SamplerHeapLayout.Type.SAMPLER2D, LIGHTMAP_KEY, IS_DRAW);
    }

    public static String key(String name) {
        return KEY_PREFIX + name;
    }

    private static SamplerHeapLayout.@Nullable Type heapType(Binding binding) {
        return switch (binding.kind()) {
            case SAMPLED -> SamplerHeapLayout.Type.SAMPLER2D;
            case TEXEL -> isUnsigned(binding.format()) ? SamplerHeapLayout.Type.USAMPLERBUFFER
                    : SamplerHeapLayout.Type.SAMPLERBUFFER;
            case UNIFORM, STORAGE -> null;
        };
    }

    private static boolean isUnsigned(@Nullable Format format) {
        return format == Format.R32_UINT || format == Format.RG32_UINT || format == Format.RGBA32_UINT;
    }
}
