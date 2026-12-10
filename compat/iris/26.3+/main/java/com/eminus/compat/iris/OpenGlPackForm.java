package com.eminus.compat.iris;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import com.eminus.gpu.Foreign;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.texture.Texture;

import com.google.common.primitives.Ints;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BlendModeStorage;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.opengl.GlRenderBackend;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.ColorAttachmentPlan;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

final class OpenGlPackForm implements PackForm {
    private static final String DH_EXTRA = "irisExtra";
    private static final String DH_POSITION = "vPosition";
    private static final int ZERO = 0;
    private static final int MAT4_FLOATS = 16;
    private static final int MAT3_FLOATS = 9;
    private static final boolean SHOULD_TRANSPOSE = false;
    private static final boolean CAN_DRAW = true;

    private final Foreign foreign;
    private final Pipeline pipeline;
    private final PackLink linked;
    private final @Nullable BlendModeOverride blendMode;
    private final List<AttachmentBlend> attachmentBlends;
    private final int[] drawBuffers;
    private final int modelView;
    private final int modelViewInverse;
    private final int projection;
    private final int projectionInverse;
    private final int normalMatrix;
    private final int dhExtra;
    private final int dhPosition;
    private final Matrix4f inverse = new Matrix4f();
    private final Matrix3f normal = new Matrix3f();

    private record AttachmentBlend(int attachment, @Nullable BlendMode mode) {
    }

    private OpenGlPackForm(Foreign foreign, Pipeline pipeline, PackLink linked,
            PackBlend<BlendModeOverride, BufferBlendInformation> blend) {
        this.foreign = foreign;
        this.pipeline = pipeline;
        this.linked = linked;
        this.blendMode = blend.mode();
        this.attachmentBlends = attachmentBlends(linked.source().getDirectives().getDrawBuffers(), linked.outputs(),
                blend.buffers());
        this.drawBuffers = IntStream.range(0, linked.outputs().attachmentCount())
                .map(attachment -> GL30C.GL_COLOR_ATTACHMENT0 + attachment).toArray();
        int program = foreign.getProgramId(pipeline);
        modelView = GL20C.glGetUniformLocation(program, PackLink.MODEL_VIEW);
        modelViewInverse = GL20C.glGetUniformLocation(program, PackLink.MODEL_VIEW_INVERSE);
        projection = GL20C.glGetUniformLocation(program, PackLink.PROJECTION);
        projectionInverse = GL20C.glGetUniformLocation(program, PackLink.PROJECTION_INVERSE);
        normalMatrix = GL20C.glGetUniformLocation(program, PackLink.NORMAL_MATRIX);
        dhExtra = GL20C.glGetAttribLocation(program, DH_EXTRA);
        dhPosition = GL20C.glGetAttribLocation(program, DH_POSITION);
    }

    static @Nullable OpenGlPackForm bind(Foreign foreign, PackProgram.LinkRequest request) {
        PackLink[] linked = new PackLink[1];
        Pipeline pipeline = foreign.pipeline(request.spec(), ours -> {
            linked[0] = PackLink.link(request.irisPipeline(), request.spec(), request.source(), request.kind(),
                    request.hasDrawParameters(), () -> request.stages().apply(ours));
            return linked[0] == null ? null : linked[0].program();
        });
        PackLink built = linked[0];
        if (built == null || !pipeline.isCompiled()) {
            foreign.release(pipeline);
            return null;
        }

        return new OpenGlPackForm(foreign, pipeline, built, request.blendOf().apply(built.source()));
    }

    static GpuTextureView gameView(Foreign foreign, Texture texture) {
        return (GpuTextureView) foreign.getGameView(texture);
    }

    @Override
    public ProgramSource getSource() {
        return linked.source();
    }

    @Override
    public GpuTextureView viewOf(Texture texture) {
        return gameView(foreign, texture);
    }

    @Override
    public boolean canDraw() {
        return CAN_DRAW;
    }

    @Override
    public void draw(Target target, Matrix4fc view, Matrix4fc projection, GpuTextureView lightmap,
            Consumer<Pass> commands) {
        try (Pass farPass = open(target)) {
            use(farPass, view, projection, lightmap);
            commands.accept(farPass);
        } finally {
            BlendModeOverride.restore();
        }
    }

    @Override
    public void release() {
        foreign.release(pipeline);
        linked.close();
    }

    private Pass open(Target target) {
        int id = GlRenderBackend.getFramebuffer(target.framebuffer().getColorViews(), target.depth());
        Pass farPass = foreign.pass(id, target.widthPixels(), target.heightPixels(), drawBuffers.length);
        IrisRenderSystem.drawBuffers(id, drawBuffers);
        return farPass;
    }

    private void use(Pass farPass, Matrix4fc view, Matrix4fc farProjection, GpuTextureView lightmap) {
        farPass.pipeline(pipeline);
        linked.bind(lightmap);
        matrices(view, farProjection);
        zeroAttribute(dhExtra);
        zeroAttribute(dhPosition);
        if (blendMode != null) {
            blendMode.apply();
        }
        attachmentBlends.forEach(blend -> BlendModeStorage.overrideBufferBlend(blend.attachment(), blend.mode()));
    }

    private void matrices(Matrix4fc view, Matrix4fc farProjection) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer matrix = stack.mallocFloat(MAT4_FLOATS);
            matrix4(modelView, view, matrix);
            matrix4(modelViewInverse, view.invert(inverse), matrix);
            matrix4(projection, farProjection, matrix);
            matrix4(projectionInverse, farProjection.invert(inverse), matrix);
            if (normalMatrix >= 0) {
                GL20C.glUniformMatrix3fv(normalMatrix, SHOULD_TRANSPOSE,
                        view.invert(inverse).transpose3x3(normal).get(stack.mallocFloat(MAT3_FLOATS)));
            }
        }
    }

    // Iris's _vert_init reads iris_TexId from these; with no array bound, zero keeps dh_hasTexture() false.
    private static void zeroAttribute(int location) {
        if (location >= 0) {
            GL30C.glVertexAttribI4ui(location, ZERO, ZERO, ZERO, ZERO);
        }
    }

    private static void matrix4(int location, Matrix4fc value, FloatBuffer scratch) {
        if (location >= 0) {
            GL20C.glUniformMatrix4fv(location, SHOULD_TRANSPOSE, value.get(scratch));
        }
    }

    private static List<AttachmentBlend> attachmentBlends(int[] packDrawBuffers, ColorAttachmentPlan.Program outputs,
            List<BufferBlendInformation> informations) {
        List<AttachmentBlend> blends = new ArrayList<>();
        informations.forEach(information -> {
            int attachment = outputs.attachment(Ints.indexOf(packDrawBuffers, information.index()));
            if (attachment >= 0) {
                blends.add(new AttachmentBlend(attachment, information.blendMode()));
            }
        });
        return blends;
    }
}
