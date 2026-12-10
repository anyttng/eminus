package com.eminus.compat.iris;

import java.nio.ByteBuffer;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import com.eminus.gpu.GameObjects;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.pass.Pass;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.WorldPassCommands;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.RenderFramebuffer;
import net.irisshaders.iris.uniforms.CommonUniforms;
import net.irisshaders.iris.vertices.ImmediateState;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2i;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

final class GamePackForm implements PackForm {
    private static final String NOT_DRAWN = "this pack program does not draw on the game's GPU path yet";
    private static final String MATRICES_LABEL = "Eminus pack pass matrices";
    private static final Set<BufferUsage> MATRICES_USAGE = EnumSet.of(BufferUsage.UNIFORM, BufferUsage.COPY_DST);
    private static final long START_OF_BUFFER = 0L;

    private final Gpu gpu;
    private final GameObjects objects;
    private final GamePackLink linked;
    private final boolean canDraw;
    private final Buffer matrices;
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix4f normal = new Matrix4f();

    private GamePackForm(Gpu gpu, GameObjects objects, GamePackLink linked, boolean canDraw) {
        this.gpu = gpu;
        this.objects = objects;
        this.linked = linked;
        this.canDraw = canDraw;
        this.matrices = gpu.buffer(MATRICES_LABEL, MATRICES_USAGE, PassMatrices.SIZE_BYTES);
    }

    static @Nullable GamePackForm link(Gpu gpu, GameObjects objects, PackProgram.LinkRequest request,
            boolean canDraw, Function<ProgramSource, RenderFramebuffer> framebufferOf,
            Function<RenderFramebuffer, GpuTextureView> depthOf) {
        GamePackLink linked = GamePackLink.link(objects, request, framebufferOf, depthOf);
        return linked == null ? null : new GamePackForm(gpu, objects, linked, canDraw);
    }

    @Override
    public ProgramSource getSource() {
        return linked.source();
    }

    @Override
    public boolean canDraw() {
        return canDraw;
    }

    @Override
    public void draw(Target target, Matrix4fc view, Matrix4fc projection, GpuTextureView lightmap,
            Consumer<Pass> commands) {
        if (!canDraw) {
            throw new UnsupportedOperationException(NOT_DRAWN);
        }

        writeMatrices(view, projection);
        PackLink.useLightmap(lightmap);
        CommonUniforms.writeDrawUniforms(linked.uniforms());
        boolean wasIgnoringPass = ImmediateState.temporarilyIgnorePass;
        ImmediateState.temporarilyIgnorePass = true;
        try (Pass farPass = open(target)) {
            farPass.bind(PassMatrices.BLOCK.getName(), matrices);
            commands.accept(farPass);
        } finally {
            ImmediateState.temporarilyIgnorePass = wasIgnoringPass;
        }
    }

    @Override
    public void release() {
        matrices.close();
        linked.close();
    }

    private Pass open(Target target) {
        List<GpuTextureView> colors = linked.isDepthOnly() ? List.of() : target.framebuffer().getColorViews();
        WorldPassCommands opened = (WorldPassCommands) Iris.getRenderBackend().createRenderPass(
                linked.source().getName(), linked.pipeline().framebuffer(), colors, target.depth(),
                new Vector2i(target.widthPixels(), target.heightPixels()));
        return new GamePackPass(opened, objects, linked.bindings(), linked.pipeline());
    }

    private void writeMatrices(Matrix4fc view, Matrix4fc projection) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer written = PassMatrices.BLOCK.into(stack.malloc(PassMatrices.SIZE_BYTES))
                    .putMat4(PassMatrices.MODEL_VIEW, view)
                    .putMat4(PassMatrices.MODEL_VIEW_INVERSE, view.invert(inverse))
                    .putMat4(PassMatrices.PROJECTION, projection)
                    .putMat4(PassMatrices.PROJECTION_INVERSE, projection.invert(inverse))
                    .putMat4(PassMatrices.NORMAL, view.normal(normal))
                    .get();
            gpu.write(matrices, START_OF_BUFFER, written);
        }
    }
}
