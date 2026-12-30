package com.eminus.client.gpu.opengl;

import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.ARBDrawIndirect;
import org.lwjgl.opengl.ARBMultiDrawIndirect;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryStack;

final class OpenGlPass implements Pass {
    private static final int COLOR_INDEX = 0;
    private static final int WRITE_ALL = 0b1111;
    private static final int WRITE_NONE = 0;
    private static final int FIRST_VERTEX = 0;
    private static final int TIGHTLY_PACKED = 0;
    private static final int UNBOUND = 0;
    private static final int VECTOR_COMPONENTS = 4;

    private static final int NO_TARGETS = 0;
    private static final int ONE_TARGET = 1;

    private final OpenGlGpu gpu;
    private final GameHandles.Bindings gameBindings;
    private final int colorTargetCount;
    private final int[] gameTextures = new int[Integer.SIZE];
    private @Nullable OpenGlPipeline pipeline;
    private int sampledUnits;

    private OpenGlPass(OpenGlGpu gpu, GameHandles.Bindings gameBindings, int colorTargetCount) {
        this.gpu = gpu;
        this.gameBindings = gameBindings;
        this.colorTargetCount = colorTargetCount;
    }

    static OpenGlPass openForeign(OpenGlGpu gpu, int framebuffer, int widthPixels, int heightPixels, int colorTargetCount) {
        GameHandles.Bindings gameBindings = GameHandles.bindings();
        GameHandles.bindFramebuffer(framebuffer);
        GameHandles.viewport(0, 0, widthPixels, heightPixels);
        GameHandles.scissor(0, 0, widthPixels, heightPixels);
        return new OpenGlPass(gpu, gameBindings, colorTargetCount);
    }

    static OpenGlPass open(OpenGlGpu gpu, PassSpec spec) {
        GameHandles.Bindings gameBindings = GameHandles.bindings();
        try {
            clear(gpu, spec);
        } catch (RuntimeException refused) {
            GameHandles.restore(gameBindings);
            throw refused;
        }
        return new OpenGlPass(gpu, gameBindings, spec.color() == null ? NO_TARGETS : ONE_TARGET);
    }

    private static void clear(OpenGlGpu gpu, PassSpec spec) {
        OpenGlTexture color = (OpenGlTexture) spec.color();
        OpenGlTexture depth = (OpenGlTexture) spec.depth();
        Texture target = spec.getTarget();
        int framebuffer = gpu.framebuffer(color, depth);
        GameHandles.bindFramebuffer(framebuffer);
        GameHandles.viewport(0, 0, target.getWidthTexels(), target.getHeightTexels());
        PassSpec.Area area = spec.getArea();
        GameHandles.scissor(area.x(), area.y(), area.widthTexels(), area.heightTexels());
        if (color != null) {
            GL20C.glDrawBuffers(GL30C.GL_COLOR_ATTACHMENT0);
        }
        clear(spec, depth);
    }

    private static void clear(PassSpec spec, @Nullable OpenGlTexture depth) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (spec.clearColor() != null) {
                GameHandles.colorMask(COLOR_INDEX, WRITE_ALL);
                GL30C.glClearBufferfv(GL11C.GL_COLOR, COLOR_INDEX,
                        spec.clearColor().get(stack.mallocFloat(VECTOR_COMPONENTS)));
            }

            if (depth != null && spec.clearDepth().isPresent()) {
                GameHandles.depthMask(true);
                GL30C.glClearBufferfv(GL11C.GL_DEPTH, COLOR_INDEX,
                        stack.floats((float) spec.clearDepth().getAsDouble()));
            }
        }
    }

    @Override
    public void pipeline(Pipeline pipeline) {
        OpenGlPipeline own = (OpenGlPipeline) pipeline;
        this.pipeline = own;
        GameHandles.useProgram(own.getProgramId());
        GameHandles.bindVertexArray(gpu.getVertexArray());

        PipelineSpec spec = own.getSpec();
        setDepth(spec.depth());
        setColor(spec.color());
        GameHandles.fillBothFaces();
    }

    private static void setDepth(PipelineSpec.@Nullable DepthTest depth) {
        if (depth == null) {
            GameHandles.noDepthTest();
        } else {
            GameHandles.depthTest(OpenGlTypes.depthFunction(depth.compare()), depth.isWriting());
        }
    }

    private void setColor(PipelineSpec.@Nullable ColorTarget color) {
        if (color == null) {
            return;
        }

        for (int index = COLOR_INDEX; index < colorTargetCount; index++) {
            GameHandles.colorMask(index, color.isWriting() ? WRITE_ALL : WRITE_NONE);
            if (color.blend() == null) {
                GameHandles.noBlend(index);
            } else {
                OpenGlTypes.BlendFactors factors = OpenGlTypes.blend(color.blend());
                GameHandles.blend(index, factors.sourceRgb(), factors.destinationRgb(), factors.sourceAlpha(),
                        factors.destinationAlpha());
            }
        }
    }

    @Override
    public void bind(String name, Buffer uniform) {
        OpenGlPipeline.Slot slot = slot(name);
        if (slot != null) {
            GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, slot.index(), ((OpenGlBuffer) uniform).getHandle());
        }
    }

    @Override
    public void bind(String name, TexelView texels) {
        OpenGlPipeline.Slot slot = slot(name);
        if (slot != null) {
            slot.requireFormat(name, texels.format());
            GameHandles.activeTexture(slot.index());
            GL11C.glBindTexture(GL31C.GL_TEXTURE_BUFFER, ((OpenGlTexelView) texels).getTextureId());
        }
    }

    @Override
    public void bind(String name, Texture texture, Sampler sampler) {
        OpenGlPipeline.Slot slot = slot(name);
        if (slot != null) {
            int unit = 1 << slot.index();
            int id = ((OpenGlTexture) texture).getId();
            GameHandles.activeTexture(slot.index());
            if ((sampledUnits & unit) == 0) {
                gameTextures[slot.index()] = GameHandles.swapTexture(id);
            } else {
                GameHandles.bindTexture(id);
            }
            GL33C.glBindSampler(slot.index(), gpu.sampler(sampler));
            sampledUnits |= unit;
        }
    }

    private OpenGlPipeline.@Nullable Slot slot(String name) {
        if (pipeline == null) {
            throw new IllegalStateException("Binding " + name + " before a pipeline was set");
        }
        return pipeline.slot(name);
    }

    @Override
    public void quadIndices(int maxIndexCount) {
        gpu.bindQuadIndices(maxIndexCount);
    }

    @Override
    public void draw(int vertexCount) {
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, FIRST_VERTEX, vertexCount);
    }

    @Override
    public void drawIndexedIndirect(Buffer commands, int firstCommand, int count) {
        GL15C.glBindBuffer(ARBDrawIndirect.GL_DRAW_INDIRECT_BUFFER, ((OpenGlBuffer) commands).getHandle());
        ARBMultiDrawIndirect.glMultiDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT,
                (long) firstCommand * INDEXED_INDIRECT_BYTES, count, TIGHTLY_PACKED);
        GL15C.glBindBuffer(ARBDrawIndirect.GL_DRAW_INDIRECT_BUFFER, UNBOUND);
    }

    @Override
    public void close() {
        for (int units = sampledUnits; units != 0; units &= units - 1) {
            int unit = Integer.numberOfTrailingZeros(units);
            GL33C.glBindSampler(unit, UNBOUND);
            GameHandles.activeTexture(unit);
            GameHandles.bindTexture(gameTextures[unit]);
        }
        GameHandles.restore(gameBindings);
    }
}
