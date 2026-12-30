package com.eminus.client.gpu.opengl;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.eminus.Eminus;
import com.eminus.client.gpu.DeviceQueries;
import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.Format;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.LinkedProgram;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.Sparse;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.Readback;
import com.eminus.gpu.buffer.Staging;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.compute.Compute;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;

import com.mojang.blaze3d.systems.RenderSystem;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.ARBClipControl;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;

public final class OpenGlGpu implements Gpu, Foreign {
    public static final String BACKEND = "own OpenGL";

    private static final String VERTEX_ARRAY_LABEL = "eminus-vertex-array";
    private static final String QUAD_INDICES_LABEL = "eminus-quad-indices";
    private static final String SAMPLER_LABEL = "eminus-sampler-";
    private static final String FRAMEBUFFER_LABEL = "eminus-framebuffer-";
    private static final String TEXEL_LABEL = "eminus-texels-";
    private static final String COPY_READ_LABEL = "eminus-framebuffer-copy-read";
    private static final String COPY_DRAW_LABEL = "eminus-framebuffer-copy-draw";
    private static final int NO_TEXTURE = 0;
    private static final int NO_FRAMEBUFFER = 0;
    private static final int NO_BUFFER = 0;
    private static final int UNBOUND = 0;
    private static final int BASE_MIP = 0;
    private static final int NO_LOD = 0;
    private static final int VERTICES_PER_QUAD = 4;
    private static final int INDICES_PER_QUAD = 6;
    private static final int[] QUAD_CORNERS = {0, 1, 2, 2, 3, 0};
    private static final long NO_ALLOCATION_LIMIT = Long.MAX_VALUE;
    private static final int ID_BITS = 32;

    private enum Borrowed {
        MAIN_COLOR,
        MAIN_DEPTH,
        LIGHTMAP
    }

    private final Capabilities capabilities;
    private final OpenGlObjects objects = new OpenGlObjects();
    private final Map<Sampler, Integer> samplers = new EnumMap<>(Sampler.class);
    private final Map<Long, Integer> framebuffers = new HashMap<>();
    private final Map<Borrowed, OpenGlTexture> borrowed = new EnumMap<>(Borrowed.class);
    private final List<OpenGlPipeline> pipelines = new ArrayList<>();
    private final Optional<Sparse> sparse;
    private final int vertexArray;
    private int quadIndices = NO_BUFFER;
    private int quadIndexCapacity;
    private int texelViewCount;
    private int copyRead = NO_FRAMEBUFFER;
    private int copyDraw = NO_FRAMEBUFFER;

    private OpenGlGpu(Capabilities capabilities) {
        this.capabilities = capabilities;
        this.sparse = OpenGlSparse.of(objects, GL.getCapabilities());
        this.vertexArray = GL30C.glGenVertexArrays();
        int gameVertexArray = GameHandles.vertexArray();
        GameHandles.bindVertexArray(vertexArray);
        GameHandles.bindVertexArray(gameVertexArray);
        objects.created(OpenGlObjects.Kind.VERTEX_ARRAY, vertexArray, VERTEX_ARRAY_LABEL);
    }

    public static OpenGlGpu create() {
        RenderSystem.assertOnRenderThread();
        GLCapabilities gl = GL.getCapabilities();
        boolean isZeroToOne = gl.GL_ARB_clip_control
                && GL11C.glGetInteger(ARBClipControl.GL_CLIP_DEPTH_MODE) == ARBClipControl.GL_ZERO_TO_ONE;

        return new OpenGlGpu(new Capabilities(BACKEND, isZeroToOne, GameHandles.isDepthReversed(),
                GameHandles.isLightmapHalfTexel(),
                gl.GL_ARB_draw_indirect, gl.GL_ARB_multi_draw_indirect, gl.GL_ARB_shader_draw_parameters,
                gl.GL_ARB_buffer_storage, NO_ALLOCATION_LIMIT,
                DeviceQueries.openGlTexelElements(), DeviceQueries.openGlFreeBytes()));
    }

    OpenGlObjects getObjects() {
        return objects;
    }

    int getVertexArray() {
        return vertexArray;
    }

    @Override
    public Capabilities getCapabilities() {
        return capabilities;
    }

    @Override
    public int getMaxTextureSideTexels(Format format) {
        return GL11C.glGetInteger(GL11C.GL_MAX_TEXTURE_SIZE);
    }

    @Override
    public void assertRenderThread() {
        RenderSystem.assertOnRenderThread();
    }

    @Override
    public Buffer buffer(String label, Set<BufferUsage> usage, long bytes) {
        return OpenGlBuffer.create(objects, capabilities.canMapPersistently(), label, bytes);
    }

    @Override
    public Buffer buffer(String label, Set<BufferUsage> usage, ByteBuffer data) {
        return OpenGlBuffer.create(objects, capabilities.canMapPersistently(), label, data);
    }

    @Override
    public void write(Buffer target, long offset, ByteBuffer data) {
        ((OpenGlBuffer) target).write(offset, data);
    }

    @Override
    public void copy(Buffer source, long sourceOffset, Buffer target, long targetOffset, long bytes) {
        OpenGlStaging.copy(((OpenGlBuffer) source).getHandle(), sourceOffset, (OpenGlBuffer) target, targetOffset, bytes);
    }

    @Override
    public OptionalLong readFreeBytes() {
        return DeviceQueries.openGlFreeBytes();
    }

    @Override
    public TexelView texelView(Buffer buffer, Format format) {
        return OpenGlTexelView.create(objects, TEXEL_LABEL + texelViewCount++, (OpenGlBuffer) buffer, format);
    }

    @Override
    public Texture texture(String label, Set<TextureUsage> usage, Format format, int widthTexels, int heightTexels, int mipCount) {
        return OpenGlTexture.create(this, label, format, widthTexels, heightTexels, mipCount);
    }

    @Override
    public void write(Texture target, int mip, int x, int y, int widthTexels, int heightTexels, ByteBuffer data) {
        ((OpenGlTexture) target).write(mip, x, y, widthTexels, heightTexels, data);
    }

    @Override
    public void copy(Texture source, Texture target, int mip, int sourceX, int sourceY, int targetX, int targetY,
            int widthTexels, int heightTexels) {
        GameHandles.Bindings game = GameHandles.bindings();
        if (copyRead == NO_FRAMEBUFFER) {
            copyRead = createCopyFramebuffer(COPY_READ_LABEL);
            copyDraw = createCopyFramebuffer(COPY_DRAW_LABEL);
        }

        GameHandles.bindFramebuffers(copyRead, copyDraw);
        GameHandles.scissor(targetX, targetY, widthTexels, heightTexels);
        attachCopy(GL30C.GL_READ_FRAMEBUFFER, ((OpenGlTexture) source).getId(), mip);
        attachCopy(GL30C.GL_DRAW_FRAMEBUFFER, ((OpenGlTexture) target).getId(), mip);
        GL30C.glBlitFramebuffer(sourceX, sourceY, sourceX + widthTexels, sourceY + heightTexels, targetX, targetY,
                targetX + widthTexels, targetY + heightTexels, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
        attachCopy(GL30C.GL_READ_FRAMEBUFFER, NO_TEXTURE, BASE_MIP);
        attachCopy(GL30C.GL_DRAW_FRAMEBUFFER, NO_TEXTURE, BASE_MIP);
        GameHandles.restore(game);
    }

    private int createCopyFramebuffer(String label) {
        int id = GL30C.glGenFramebuffers();
        GameHandles.bindFramebuffer(id);
        objects.created(OpenGlObjects.Kind.FRAMEBUFFER, id, label);
        return id;
    }

    private static void attachCopy(int binding, int texture, int mip) {
        GL30C.glFramebufferTexture2D(binding, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, texture, mip);
    }

    @Override
    public Texture getMainColor() {
        return borrowed(Borrowed.MAIN_COLOR, GameHandles.mainColor());
    }

    @Override
    public Texture getMainDepth() {
        return borrowed(Borrowed.MAIN_DEPTH, GameHandles.mainDepth());
    }

    @Override
    public Texture getLightmap() {
        return borrowed(Borrowed.LIGHTMAP, GameHandles.lightmap());
    }

    private OpenGlTexture borrowed(Borrowed slot, GameHandles.Handle handle) {
        OpenGlTexture kept = borrowed.get(slot);
        if (kept != null && kept.isBorrowedFrom(handle)) {
            return kept;
        }

        OpenGlTexture isFresh = OpenGlTexture.borrowed(handle);
        if (kept != null) {
            textureClosed(kept.getId());
        }
        borrowed.put(slot, isFresh);
        return isFresh;
    }

    @Override
    public Pipeline pipeline(PipelineSpec spec) {
        OpenGlPipeline pipeline = OpenGlPipeline.of(objects, spec);
        pipelines.add(pipeline);
        return pipeline;
    }

    @Override
    public Pipeline pipeline(PipelineSpec spec, int firstTextureUnit, UnaryOperator<ShaderSources> sources) {
        OpenGlPipeline pipeline = OpenGlPipeline.of(objects, spec, firstTextureUnit, sources);
        pipelines.add(pipeline);
        return pipeline;
    }

    @Override
    public Pipeline pipeline(PipelineSpec spec, Function<ShaderSources, @Nullable LinkedProgram> link) {
        OpenGlPipeline pipeline = OpenGlPipeline.ofLinked(spec, link);
        pipelines.add(pipeline);
        return pipeline;
    }

    @Override
    public void release(Pipeline pipeline) {
        OpenGlPipeline own = (OpenGlPipeline) pipeline;
        if (pipelines.remove(own)) {
            own.delete(objects);
        }
    }

    @Override
    public int getProgramId(Pipeline pipeline) {
        return ((OpenGlPipeline) pipeline).getProgramId();
    }

    @Override
    public int getTextureUnitCount(Pipeline pipeline) {
        return ((OpenGlPipeline) pipeline).getTextureUnitCount();
    }

    @Override
    public int getTextureId(Texture texture) {
        return ((OpenGlTexture) texture).getId();
    }

    @Override
    public Object getGameView(Texture texture) {
        throw new UnsupportedOperationException("The game's device has no texture views on this line");
    }

    @Override
    public Pass pass(PassSpec spec) {
        return OpenGlPass.open(this, spec);
    }

    @Override
    public Pass pass(int framebuffer, int widthTexels, int heightTexels, int colorTargetCount) {
        return OpenGlPass.openForeign(this, framebuffer, widthTexels, heightTexels, colorTargetCount);
    }

    @Override
    public void copyDepth(Texture color, Texture from, Texture to) {
        OpenGlTexture carrier = (OpenGlTexture) color;
        GameHandles.Bindings game = GameHandles.bindings();
        GameHandles.bindFramebuffers(framebuffer(carrier, (OpenGlTexture) from),
                framebuffer(carrier, (OpenGlTexture) to));
        GameHandles.scissor(0, 0, to.getWidthTexels(), to.getHeightTexels());
        GL30C.glBlitFramebuffer(0, 0, from.getWidthTexels(), from.getHeightTexels(), 0, 0, to.getWidthTexels(), to.getHeightTexels(),
                GL11C.GL_DEPTH_BUFFER_BIT, GL11C.GL_NEAREST);
        GameHandles.restore(game);
    }

    @Override
    public Staging staging(String label, int bytes, boolean isPersistentlyMapped) {
        return OpenGlStaging.create(objects, label, bytes, isPersistentlyMapped && capabilities.canMapPersistently());
    }

    @Override
    public Readback readback(String label, int maxBytes) {
        return OpenGlReadback.create(objects, label, maxBytes);
    }

    @Override
    public Optional<Compute> getCompute() {
        return Optional.empty();
    }

    @Override
    public Optional<Foreign> getForeign() {
        return Optional.of(this);
    }

    @Override
    public Optional<GameObjects> getGameObjects() {
        return Optional.empty();
    }

    @Override
    public Optional<Sparse> getSparse() {
        return sparse;
    }

    int sampler(Sampler sampler) {
        return samplers.computeIfAbsent(sampler, this::createSampler);
    }

    private int createSampler(Sampler sampler) {
        int id = GL33C.glGenSamplers();
        GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        switch (sampler) {
            case NEAREST -> {
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
                GL33C.glSamplerParameteri(id, GL12C.GL_TEXTURE_MAX_LOD, NO_LOD);
            }
            case LINEAR -> {
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
                GL33C.glSamplerParameteri(id, GL12C.GL_TEXTURE_MAX_LOD, NO_LOD);
            }
            case NEAREST_MIPPED -> {
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_LINEAR);
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            }
            case LINEAR_MIPPED -> {
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR);
                GL33C.glSamplerParameteri(id, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
            }
        }
        objects.created(OpenGlObjects.Kind.SAMPLER, id, SAMPLER_LABEL + sampler.name().toLowerCase(Locale.ROOT));
        return id;
    }

    int framebuffer(@Nullable OpenGlTexture color, @Nullable OpenGlTexture depth) {
        int colorId = color == null ? NO_TEXTURE : color.getId();
        int depthId = depth == null ? NO_TEXTURE : depth.getId();
        return framebuffers.computeIfAbsent(key(colorId, depthId), key -> createFramebuffer(colorId, depthId));
    }

    private int createFramebuffer(int color, int depth) {
        int id = GL30C.glGenFramebuffers();
        GameHandles.bindFramebuffer(id);
        if (color == NO_TEXTURE) {
            GL11C.glDrawBuffer(GL11C.GL_NONE);
            GL11C.glReadBuffer(GL11C.GL_NONE);
        } else {
            GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, color,
                    BASE_MIP);
        }
        GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth,
                BASE_MIP);
        int status = GL30C.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER);
        if (status != GL30C.GL_FRAMEBUFFER_COMPLETE) {
            GameHandles.bindFramebuffer(UNBOUND);
            GameHandles.deleteFramebuffer(id);
            throw new IllegalStateException("Framebuffer of textures " + color + " and " + depth
                    + " is incomplete: status " + status);
        }

        objects.created(OpenGlObjects.Kind.FRAMEBUFFER, id, FRAMEBUFFER_LABEL + color + "-" + depth);
        return id;
    }

    void textureClosed(int texture) {
        Iterator<Map.Entry<Long, Integer>> entries = framebuffers.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<Long, Integer> entry = entries.next();
            if (colorOf(entry.getKey()) == texture || depthOf(entry.getKey()) == texture) {
                GameHandles.deleteFramebuffer(entry.getValue());
                objects.deleted(OpenGlObjects.Kind.FRAMEBUFFER);
                entries.remove();
            }
        }
    }

    private static long key(int color, int depth) {
        return ((long) color << ID_BITS) | Integer.toUnsignedLong(depth);
    }

    private static int colorOf(long key) {
        return (int) (key >>> ID_BITS);
    }

    private static int depthOf(long key) {
        return (int) key;
    }

    void bindQuadIndices(int maxIndexCount) {
        boolean isFresh = quadIndices == NO_BUFFER;
        if (isFresh) {
            quadIndices = GL15C.glGenBuffers();
        }

        GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, quadIndices);
        if (isFresh) {
            objects.created(OpenGlObjects.Kind.BUFFER, quadIndices, QUAD_INDICES_LABEL);
        }

        if (quadIndexCapacity < maxIndexCount) {
            fillQuadIndices(maxIndexCount);
        }
    }

    private void fillQuadIndices(int maxIndexCount) {
        int quadCount = Math.ceilDiv(maxIndexCount, INDICES_PER_QUAD);
        IntBuffer indices = MemoryUtil.memAllocInt(quadCount * INDICES_PER_QUAD);
        try {
            for (int quad = 0; quad < quadCount; quad++) {
                for (int corner : QUAD_CORNERS) {
                    indices.put(quad * VERTICES_PER_QUAD + corner);
                }
            }
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, indices.flip(), GL15C.GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(indices);
        }
        quadIndexCapacity = quadCount * INDICES_PER_QUAD;
    }

    @Override
    public void close() {
        RenderSystem.assertOnRenderThread();
        pipelines.forEach(pipeline -> pipeline.delete(objects));
        pipelines.clear();
        for (int sampler : samplers.values()) {
            GL33C.glDeleteSamplers(sampler);
            objects.deleted(OpenGlObjects.Kind.SAMPLER);
        }
        samplers.clear();
        for (int framebuffer : framebuffers.values()) {
            GameHandles.deleteFramebuffer(framebuffer);
            objects.deleted(OpenGlObjects.Kind.FRAMEBUFFER);
        }
        framebuffers.clear();
        deleteCopyFramebuffers();
        borrowed.clear();
        if (quadIndices != NO_BUFFER) {
            GL15C.glDeleteBuffers(quadIndices);
            objects.deleted(OpenGlObjects.Kind.BUFFER);
            quadIndices = NO_BUFFER;
        }
        GL30C.glDeleteVertexArrays(vertexArray);
        objects.deleted(OpenGlObjects.Kind.VERTEX_ARRAY);
        Eminus.LOGGER.info("[eminus/gl] objects live={}{}", objects.liveTotal(), objects.report());
    }

    private void deleteCopyFramebuffers() {
        if (copyRead == NO_FRAMEBUFFER) {
            return;
        }

        GameHandles.deleteFramebuffer(copyRead);
        GameHandles.deleteFramebuffer(copyDraw);
        objects.deleted(OpenGlObjects.Kind.FRAMEBUFFER);
        objects.deleted(OpenGlObjects.Kind.FRAMEBUFFER);
        copyRead = NO_FRAMEBUFFER;
        copyDraw = NO_FRAMEBUFFER;
    }
}
