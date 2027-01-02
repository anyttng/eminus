package com.eminus.render.far.client.shadow;

import com.eminus.gpu.Capabilities;
import com.eminus.gpu.pipeline.PipelineSpec;

public enum ShadowQuads {
    WHOLE,
    PIECES;

    public static ShadowQuads of(Capabilities capabilities) {
        return capabilities.hasDrawParameters() ? PIECES : WHOLE;
    }

    public boolean isPieces() {
        return this == PIECES;
    }

    public PipelineSpec.Builder defineShadowPass(PipelineSpec.Builder builder) {
        builder.withDefine("SHADOW_PASS");
        return isPieces() ? builder.withDefine("SHADOW_PIECES") : builder;
    }
}
