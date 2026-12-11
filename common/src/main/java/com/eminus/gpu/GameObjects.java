package com.eminus.gpu;

import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;

import org.jspecify.annotations.Nullable;

// mc/26.3: hands its pack host the game's objects on the game's GPU path.
public interface GameObjects {
    Object slice(Buffer buffer);

    Object slice(Buffer buffer, long offset, long bytes);

    Object format(Format format);

    Object view(Texture texture);

    Object sampler(Sampler sampler);

    Object reserveQuadIndices(int maxIndexCount);

    Object getQuadIndexType();

    Object pipeline(PipelineSpec spec);

    @Nullable ShaderSources readSources(PipelineSpec spec);

    void copyDepth(Texture from, Texture to);

    void clearDepth(Texture depth, double value);
}
