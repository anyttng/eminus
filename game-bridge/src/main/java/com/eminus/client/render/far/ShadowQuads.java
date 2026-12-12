package com.eminus.client.render.far;

import com.eminus.gpu.Capabilities;
import com.eminus.gpu.pipeline.PipelineSpec;

enum ShadowQuads {
    WHOLE,
    PIECES;

    static ShadowQuads of(Capabilities capabilities) {
        return capabilities.hasDrawParameters() ? PIECES : WHOLE;
    }

    boolean isPieces() {
        return this == PIECES;
    }

    PipelineSpec.Builder defineShadowPass(PipelineSpec.Builder builder) {
        builder.withDefine("SHADOW_PASS");
        return isPieces() ? builder.withDefine("SHADOW_PIECES") : builder;
    }
}
