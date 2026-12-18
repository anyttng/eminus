package com.eminus.client.gpu.opengl;

import java.nio.IntBuffer;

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

    private static final int RECT_INTS = 4;
    private static final int RECT_X = 0;
    private static final int RECT_Y = 1;
    private static final int RECT_WIDTH = 2;
    private static final int RECT_HEIGHT = 3;

    private final OpenGlGpu gpu;
    private final int colorTargetCount;
    private final Found found;
    private @Nullable OpenGlPipeline pipeline;

    private record Found(int viewportX, int viewportY, int viewportWidthPixels, int viewportHeightPixels, boolean isScissored,
            int scissorX, int scissorY, int scissorWidthPixels, int scissorHeightPixels) {
        static Found now() {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer viewport = stack.mallocInt(RECT_INTS);
                IntBuffer scissor = stack.mallocInt(RECT_INTS);
                GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
                GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, scissor);
                return new Found(viewport.get(RECT_X), viewport.get(RECT_Y), viewport.get(RECT_WIDTH),
                        viewport.get(RECT_HEIGHT), GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST), scissor.get(RECT_X),
                        scissor.get(RECT_Y), scissor.get(RECT_WIDTH), scissor.get(RECT_HEIGHT));
            }
        }

        void restore() {
            GameHandles.viewport(viewportX, viewportY, viewportWidthPixels, viewportHeightPixels);
            GameHandles.scissor(isScissored, scissorX, scissorY, scissorWidthPixels, scissorHeightPixels);
        }
    }

    private OpenGlPass(OpenGlGpu gpu, int colorTargetCount, Found found) {
        this.gpu = gpu;
        this.colorTargetCount = colorTargetCount;
        this.found = found;
    }

    static OpenGlPass openForeign(OpenGlGpu gpu, int framebuffer, int widthPixels, int heightPixels, int colorTargetCount) {
        Found found = Found.now();
        GameHandles.bindFramebuffer(framebuffer);
        GameHandles.viewport(0, 0, widthPixels, heightPixels);
        GameHandles.scissor(0, 0, widthPixels, heightPixels);
        return new OpenGlPass(gpu, colorTargetCount, found);
    }

    static OpenGlPass open(OpenGlGpu gpu, PassSpec spec) {
        OpenGlTexture color = (OpenGlTexture) spec.color();
        OpenGlTexture depth = (OpenGlTexture) spec.depth();
        Texture target = spec.getTarget();
        int framebuffer = gpu.framebuffer(color, depth);
        Found found = Found.now();
        GameHandles.bindFramebuffer(framebuffer);
        GameHandles.viewport(0, 0, target.getWidthTexels(), target.getHeightTexels());
        GameHandles.scissor(0, 0, target.getWidthTexels(), target.getHeightTexels());
        if (color != null) {
            GL20C.glDrawBuffers(GL30C.GL_COLOR_ATTACHMENT0);
        }
        clear(spec, depth);
        return new OpenGlPass(gpu, color == null ? NO_TARGETS : ONE_TARGET, found);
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
        GL20C.glUseProgram(own.getProgramId());
        GL30C.glBindVertexArray(gpu.getVertexArray());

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
            GameHandles.activeTexture(slot.index());
            GameHandles.bindTexture(((OpenGlTexture) texture).getId());
            GL33C.glBindSampler(slot.index(), gpu.sampler(sampler));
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
        GL30C.glBindVertexArray(UNBOUND);
        GL20C.glUseProgram(UNBOUND);
        GameHandles.bindFramebuffer(UNBOUND);
        found.restore();
    }
}
