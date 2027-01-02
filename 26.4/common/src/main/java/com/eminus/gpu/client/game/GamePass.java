package com.eminus.gpu.client.game;

import java.util.Objects;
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
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;

final class GamePass implements Pass {
    private static final int INSTANCE_COUNT = 1;
    private static final int FIRST_VERTEX = 0;
    private static final int FIRST_INSTANCE = 0;

    private final RenderPass pass;

    private GamePass(RenderPass pass) {
        this.pass = pass;
    }

    static GamePass open(PassSpec spec) {
        GameTexture color = (GameTexture) spec.color();
        GameTexture depth = (GameTexture) spec.depth();
        if (color == null) {
            return openDepthOnly(spec, Objects.requireNonNull(depth, "a pass without color draws into depth"));
        }

        RenderPassLayout layout = GameLayouts.of(color.getFormat(), depth == null ? null : depth.getFormat());
        return new GamePass(RenderSystem.getDevice().createCommandEncoder().createRenderPass(spec::label, layout,
                color.getView(), Optional.ofNullable(spec.clearColor()), depth == null ? null : depth.getView(),
                spec.clearDepth(), area(spec)));
    }

    private static GamePass openDepthOnly(PassSpec spec, GameTexture depth) {
        RenderPassDescriptor.Builder descriptor = RenderPassDescriptor.builder(spec::label,
                GameLayouts.of(null, depth.getFormat()));
        if (spec.clearDepth().isPresent()) {
            descriptor.withAttachment(depth.getView(), (float) spec.clearDepth().getAsDouble());
        } else {
            descriptor.withAttachment(depth.getView());
        }
        return new GamePass(RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                descriptor.build(area(spec))));
    }

    private static RenderPass.RenderArea area(PassSpec spec) {
        PassSpec.Area area = spec.getArea();
        return new RenderPass.RenderArea(area.x(), area.y(), area.widthTexels(), area.heightTexels());
    }

    @Override
    public void pipeline(Pipeline pipeline) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(((GamePipeline) pipeline).pipeline(), pass.activeSubpass()));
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
