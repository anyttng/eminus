package com.eminus.gpu.client.game;

import java.util.Optional;

import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.client.game.resource.GameTexture;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

final class GamePass implements Pass {
    private static final int INSTANCE_COUNT = 1;
    private static final int FIRST_VERTEX = 0;
    private static final int FIRST_INSTANCE = 0;

    private final RenderPass pass;

    private GamePass(RenderPass pass) {
        this.pass = pass;
    }

    static GamePass open(PassSpec spec) {
        RenderPassDescriptor.Builder descriptor = RenderPassDescriptor.builder(spec::label);
        if (spec.color() != null) {
            descriptor.withColorAttachment(((GameTexture) spec.color()).getView(), Optional.ofNullable(spec.clearColor()));
        }
        if (spec.depth() != null) {
            descriptor.withDepthAttachment(((GameTexture) spec.depth()).getView(), spec.clearDepth());
        }
        PassSpec.Area area = spec.getArea();
        descriptor.withRenderArea(new RenderPass.RenderArea(area.x(), area.y(), area.widthTexels(),
                area.heightTexels()));

        return new GamePass(RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build()));
    }

    @Override
    public void pipeline(Pipeline pipeline) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(((GamePipeline) pipeline).pipeline()));
    }

    @Override
    public void bind(String name, Buffer uniform) {
        pass.setUniform(name, GameTypes.buffer(uniform));
    }

    @Override
    public void bind(String name, TexelView texels) {
        pass.setUniform(name, GameTypes.buffer(texels.buffer()));
    }

    @Override
    public void bind(String name, Texture texture, Sampler sampler) {
        pass.setUniform(name, ((GameTexture) texture).getView(), GameTypes.sampler(sampler));
    }

    @Override
    public void quadIndices(int maxIndexCount) {
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        pass.setIndexBuffer(indices.getBuffer(maxIndexCount), indices.type());
    }

    @Override
    public void draw(int vertexCount) {
        pass.draw(vertexCount, INSTANCE_COUNT, FIRST_VERTEX, FIRST_INSTANCE);
    }

    @Override
    public void drawIndexedIndirect(Buffer commands, int firstCommand, int count) {
        pass.drawIndexedIndirect(GameTypes.indexedIndirect(commands, firstCommand, count), count);
    }

    @Override
    public void close() {
        pass.close();
    }
}
