package com.eminus.compat.iris.game;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.eminus.compat.iris.state.PackHeap;
import com.eminus.gpu.pipeline.Binding;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.backend.WorldPassCommands;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.jspecify.annotations.Nullable;

public final class GameBindings {
    private static final boolean IS_DEFAULT_SAMPLER = false;
    private static final String IN_PASS = "a texel buffer binds inside an open pass";
    private static final String NO_STORAGE = "a pack program on the game's GPU path takes no storage buffer: ";
    private static final String BOUND ="a pass binds every resource its program declares before it draws: ";

    private final Map<String, Texture> textures = new HashMap<>();
    private final Map<String, Texels> texels = new HashMap<>();
    private final Map<String, List<GpuBufferSlice>> blocks = new HashMap<>();
    private @Nullable WorldPassCommands pass;

    private record Texture(GpuTextureView view, GpuSampler sampler) {
    }

    private record Texels(GpuBufferSlice slice, GpuFormat format) {
    }

    public void register(List<Binding> bindings, ProgramSamplers resources, DrawUniforms uniforms) {
        for (Binding binding : bindings) {
            String name = binding.name();
            switch (binding.kind()) {
                case SAMPLED -> resources.addDrawTextureSampler(new SamplerHolder.TextureBinding(PackHeap.key(name),
                        () -> textureOf(name).view(), () -> GlSampler.NEAREST, () -> textureOf(name).sampler()),
                        IS_DEFAULT_SAMPLER, name);
                case TEXEL -> resources.addTexelSampler(name, PackHeap.key(name), () -> texelViewOf(name));
                case UNIFORM -> {
                }
                case STORAGE -> throw new IllegalArgumentException(NO_STORAGE + name);
            }
        }
        uniforms.setUniformBuffers(() -> blocks);
    }

    void bindTexture(String name, GpuTextureView view, GpuSampler sampler) {
        textures.put(name, new Texture(view, sampler));
    }

    void bindTexels(String name, GpuBufferSlice slice, GpuFormat format) {
        texels.put(name, new Texels(slice, format));
    }

    void bindBlock(String name, GpuBufferSlice slice) {
        blocks.put(name, List.of(slice));
    }

    void beginPass(WorldPassCommands opened) {
        pass = opened;
    }

    void endPass() {
        pass = null;
        textures.clear();
        texels.clear();
        blocks.clear();
    }

    private Texture textureOf(String name) {
        return Objects.requireNonNull(textures.get(name), BOUND + name);
    }

    private long texelViewOf(String name) {
        Texels bound = Objects.requireNonNull(texels.get(name), BOUND + name);
        return Objects.requireNonNull(pass, IN_PASS).getTexelBufferView(bound.slice(), bound.format());
    }
}
