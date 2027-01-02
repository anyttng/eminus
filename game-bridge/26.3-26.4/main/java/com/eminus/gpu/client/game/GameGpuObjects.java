package com.eminus.gpu.client.game;

import com.eminus.gpu.Format;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.client.ShaderText;
import com.eminus.gpu.client.game.resource.GameTexture;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import org.jspecify.annotations.Nullable;

record GameGpuObjects(GpuDevice device) implements GameObjects {
    private static final boolean IS_VERTEX_INDEX_ALIASED = false;
    private static final int BASE_MIP = 0;
    private static final int ORIGIN = 0;

    @Override
    public Object slice(Buffer buffer) {
        return GameTypes.buffer(buffer).slice();
    }

    @Override
    public Object slice(Buffer buffer, long offset, long bytes) {
        return GameTypes.buffer(buffer).slice(offset, bytes);
    }

    @Override
    public Object format(Format format) {
        return GameTypes.format(format);
    }

    @Override
    public Object view(Texture texture) {
        return ((GameTexture) texture).getView();
    }

    @Override
    public Object sampler(Sampler sampler) {
        return GameTypes.sampler(sampler);
    }

    @Override
    public Object reserveQuadIndices(int maxIndexCount) {
        return RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxIndexCount);
    }

    @Override
    public Object getQuadIndexType() {
        return RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).type();
    }

    @Override
    public Object pipeline(PipelineSpec spec) {
        return GamePipeline.renderPipeline(spec);
    }

    @Override
    public @Nullable ShaderSources readSources(PipelineSpec spec) {
        return ShaderText.read(spec, IS_VERTEX_INDEX_ALIASED);
    }

    @Override
    public void copyDepth(Texture from, Texture to) {
        device.createCommandEncoder().copyTextureToTexture(((GameTexture) from).getTexture(),
                ((GameTexture) to).getTexture(), BASE_MIP, ORIGIN, ORIGIN, ORIGIN, ORIGIN, from.getWidthTexels(),
                from.getHeightTexels());
    }

    @Override
    public void clearDepth(Texture depth, double value) {
        device.createCommandEncoder().clearDepthTexture(((GameTexture) depth).getTexture(), value);
    }
}
