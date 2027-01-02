package com.eminus.compat.iris.game;

import com.eminus.gpu.GameObjects;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.backend.GraphicsPipeline;
import net.irisshaders.iris.backend.WorldPassCommands;

public final class GamePackPass implements Pass {
    private static final String LINKED = "a pack pass draws with the program its pack host linked";
    private static final int INSTANCE_COUNT = 1;
    private static final int FIRST_VERTEX = 0;
    private static final int FIRST_INSTANCE = 0;

    private final WorldPassCommands pass;
    private final GameObjects objects;
    private final GameBindings bindings;
    private final GraphicsPipeline pipeline;

    public GamePackPass(WorldPassCommands pass, GameObjects objects, GameBindings bindings, GraphicsPipeline pipeline) {
        this.pass = pass;
        this.objects = objects;
        this.bindings = bindings;
        this.pipeline = pipeline;
        bindings.beginPass(pass);
    }

    @Override
    public void pipeline(Pipeline ours) {
        throw new UnsupportedOperationException(LINKED);
    }

    @Override
    public void bind(String name, Buffer uniform) {
        bindings.bindBlock(name, (GpuBufferSlice) objects.slice(uniform));
    }

    @Override
    public void bind(String name, TexelView texels) {
        bindings.bindTexels(name, (GpuBufferSlice) objects.slice(texels.buffer()),
                (GpuFormat) objects.format(texels.format()));
    }

    @Override
    public void bind(String name, Texture texture, Sampler sampler) {
        bindings.bindTexture(name, (GpuTextureView) objects.view(texture), (GpuSampler) objects.sampler(sampler));
    }

    @Override
    public void quadIndices(int maxIndexCount) {
        pass.setIndexBuffer((GpuBuffer) objects.reserveQuadIndices(maxIndexCount),
                (IndexType) objects.getQuadIndexType());
    }

    @Override
    public void draw(int vertexCount) {
        pass.bindPipeline(pipeline);
        pass.draw(vertexCount, INSTANCE_COUNT, FIRST_VERTEX, FIRST_INSTANCE);
    }

    @Override
    public void drawIndexedIndirect(Buffer commands, int firstCommand, int count) {
        pass.bindPipeline(pipeline);
        pass.drawIndexedIndirect((GpuBufferSlice) objects.slice(commands, (long) firstCommand * INDEXED_INDIRECT_BYTES,
                (long) count * INDEXED_INDIRECT_BYTES), count);
    }

    @Override
    public void close() {
        try {
            pass.close();
        } finally {
            bindings.endPass();
        }
    }
}
