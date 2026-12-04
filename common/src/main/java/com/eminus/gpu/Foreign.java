package com.eminus.gpu;

import java.util.function.UnaryOperator;

import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;

public interface Foreign {
    Pipeline pipeline(PipelineSpec spec, int firstTextureUnit, UnaryOperator<ShaderSources> sources);

    void release(Pipeline pipeline);

    int getProgramId(Pipeline pipeline);

    int getTextureUnitCount(Pipeline pipeline);

    int getTextureId(Texture texture);

    Pass pass(int framebuffer, int widthPixels, int heightPixels, int colorTargetCount);

    void copyDepth(Texture color, Texture from, Texture to);
}
