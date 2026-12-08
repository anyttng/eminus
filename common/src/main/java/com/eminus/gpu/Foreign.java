package com.eminus.gpu;

import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;

import org.jspecify.annotations.Nullable;

public interface Foreign {
    Pipeline pipeline(PipelineSpec spec, int firstTextureUnit, UnaryOperator<ShaderSources> sources);

    // mc/26.3: wraps the program its pack host links from the spec's sources.
    Pipeline pipeline(PipelineSpec spec, Function<ShaderSources, @Nullable LinkedProgram> link);

    void release(Pipeline pipeline);

    int getProgramId(Pipeline pipeline);

    int getTextureUnitCount(Pipeline pipeline);

    int getTextureId(Texture texture);

    // mc/26.3: hands its pack host the game's view of a texture created on the game's device.
    Object getGameView(Texture texture);

    Pass pass(int framebuffer, int widthPixels, int heightPixels, int colorTargetCount);

    void copyDepth(Texture color, Texture from, Texture to);
}
