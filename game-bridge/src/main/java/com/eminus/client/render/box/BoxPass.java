package com.eminus.client.render.box;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.box.BoxRecords;
import com.eminus.box.BoxRegistry;
import com.eminus.box.BoxSnapshot;
import com.eminus.client.frame.FaceShade;
import com.eminus.client.frame.GameFog;
import com.eminus.client.frame.GameFrame;
import com.eminus.client.render.far.FarTarget;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.Std140;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.Blend;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.CameraOrigin;

import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

public final class BoxPass implements AutoCloseable {
    public static final Std140.Block BLOCK = Std140.block("Boxes");
    public static final Format TEXEL_FORMAT = Format.RGBA32_UINT;

    private static final Std140.Member PROJ_VIEW = BLOCK.add(Std140.Type.MAT4, "BoxProjView");
    private static final Std140.Member VIEW = BLOCK.add(Std140.Type.MAT4, "BoxView");
    private static final Std140.Member FOG_COLOR = BLOCK.add(Std140.Type.VEC4, "BoxFogColor");
    private static final Std140.Member CAMERA_BLOCK_POS = BLOCK.add(Std140.Type.IVEC3, "BoxCameraBlockPos");
    private static final Std140.Member CAMERA_OFFSET = BLOCK.add(Std140.Type.VEC3, "BoxCameraOffset");
    private static final Std140.Member SHADE_DOWN = BLOCK.add(Std140.Type.FLOAT, "BoxShadeDown");
    private static final Std140.Member SHADE_UP = BLOCK.add(Std140.Type.FLOAT, "BoxShadeUp");
    private static final Std140.Member SHADE_NORTH = BLOCK.add(Std140.Type.FLOAT, "BoxShadeNorth");
    private static final Std140.Member SHADE_SOUTH = BLOCK.add(Std140.Type.FLOAT, "BoxShadeSouth");
    private static final Std140.Member SHADE_WEST = BLOCK.add(Std140.Type.FLOAT, "BoxShadeWest");
    private static final Std140.Member SHADE_EAST = BLOCK.add(Std140.Type.FLOAT, "BoxShadeEast");
    private static final Std140.Member NEAR_PLANE = BLOCK.add(Std140.Type.FLOAT, "BoxNearPlane");
    private static final Std140.Member FOG_START = BLOCK.add(Std140.Type.FLOAT, "BoxFogStart");
    private static final Std140.Member FOG_END = BLOCK.add(Std140.Type.FLOAT, "BoxFogEnd");
    private static final int SIZE_BYTES = BLOCK.sealSizeBytes();

    private static final Location SHADER = new Location(Eminus.MODID, "core/far_boxes");
    private static final Location FAR_PIPELINE = new Location(Eminus.MODID, "far_boxes");
    private static final Location NEAR_PIPELINE = new Location(Eminus.MODID, "near_boxes");
    private static final String FAR_LABEL = "eminus-far-boxes";
    private static final String NEAR_LABEL = "eminus-near-boxes";
    private static final String RECORDS_LABEL = "eminus-box-records";
    private static final String RECORDS = "BoxRecords";
    private static final String LIGHTMAP = "Lightmap";
    private static final Set<BufferUsage> UNIFORM_USAGE = EnumSet.of(BufferUsage.UNIFORM, BufferUsage.COPY_DST);
    private static final Set<BufferUsage> RECORD_USAGE = EnumSet.of(BufferUsage.TEXEL, BufferUsage.COPY_DST);
    private static final Vector4fc NO_FOG = new Vector4f();
    private static final float NO_NEAR_PLANE = 0.0F;
    private static final long START_OF_BUFFER = 0L;
    private static final long NOTHING_UPLOADED = -1L;

    private final Gpu gpu;
    private final Pipeline far;
    private final Pipeline near;
    private final Buffer farUniform;
    private final Buffer nearUniform;

    private @Nullable Buffer records;
    private @Nullable TexelView texels;
    private ByteBuffer scratch = ByteBuffer.allocateDirect(0);
    private long version = NOTHING_UPLOADED;
    private int count;

    private BoxPass(Gpu gpu, Pipeline far, Pipeline near, Buffer farUniform, Buffer nearUniform) {
        this.gpu = gpu;
        this.far = far;
        this.near = near;
        this.farUniform = farUniform;
        this.nearUniform = nearUniform;
    }

    public static BoxPass create(Gpu gpu, DepthConvention depth) {
        gpu.assertRenderThread();
        return new BoxPass(gpu,
                gpu.pipeline(pipeline(FAR_PIPELINE, depth, gpu, FarTarget.COLOR_FORMAT).build()),
                gpu.pipeline(pipeline(NEAR_PIPELINE, depth, gpu, gpu.getMainColor().getFormat())
                        .withDefine("NEAR_RANGE").build()),
                gpu.buffer(FAR_LABEL, UNIFORM_USAGE, SIZE_BYTES), gpu.buffer(NEAR_LABEL, UNIFORM_USAGE, SIZE_BYTES));
    }

    public List<Pipeline> pipelines() {
        return List.of(far, near);
    }

    public boolean hasBoxes() {
        return count > 0;
    }

    public void update(BoxRegistry registry, String dimension) {
        gpu.assertRenderThread();
        if (registry.version() == version) {
            return;
        }

        BoxSnapshot snapshot = registry.snapshot(dimension);
        version = snapshot.version();
        count = snapshot.boxes().size();
        if (count == 0) {
            return;
        }

        long bytes = BoxRecords.bytes(count);
        Buffer target = reserve(bytes);
        scratch.clear();
        BoxRecords.write(snapshot.boxes(), scratch);
        scratch.flip();
        gpu.write(target, START_OF_BUFFER, scratch);
    }

    private Buffer reserve(long bytes) {
        Buffer target = records;
        if (target == null || target.getSizeBytes() < bytes) {
            long capacityBytes = target == null ? bytes : Math.max(bytes, target.getSizeBytes() * 2);
            closeRecords();
            target = gpu.buffer(RECORDS_LABEL, RECORD_USAGE, capacityBytes);
            records = target;
            texels = gpu.texelView(target, TEXEL_FORMAT);
        }
        if (scratch.capacity() < bytes) {
            scratch = ByteBuffer.allocateDirect(Math.toIntExact(bytes)).order(ByteOrder.nativeOrder());
        }

        return target;
    }

    public void drawFar(FarTarget target, Matrix4fc farViewProjection, Matrix4fc view, GameFrame game) {
        if (count == 0) {
            return;
        }

        write(farUniform, farViewProjection, view, game, NO_NEAR_PLANE, NO_FOG, 0.0F, 0.0F);
        draw(far, farUniform, PassSpec.of(FAR_LABEL, target.getColor(), null)
                .withDepth(target.getDepth(), OptionalDouble.empty()));
    }

    public void drawNear(Texture color, Texture depth, Matrix4fc gameViewProjection, Matrix4fc view, GameFrame game,
            float nearPlane) {
        if (count == 0) {
            return;
        }

        GameFog fog = game.fog();
        write(nearUniform, gameViewProjection, view, game, nearPlane, fog.color(), fog.environmentalStart(),
                fog.environmentalEnd());
        draw(near, nearUniform, PassSpec.of(NEAR_LABEL, color, null).withDepth(depth, OptionalDouble.empty()));
    }

    @Override
    public void close() {
        closeRecords();
        farUniform.close();
        nearUniform.close();
    }

    private void draw(Pipeline pipeline, Buffer uniform, PassSpec spec) {
        gpu.assertRenderThread();
        try (Pass pass = gpu.pass(spec)) {
            pass.pipeline(pipeline);
            pass.bind(BLOCK.getName(), uniform);
            pass.bind(RECORDS, Objects.requireNonNull(texels, "boxes are drawn only once records hold them"));
            pass.bind(LIGHTMAP, gpu.getLightmap(), Sampler.LINEAR);
            pass.draw(count * BoxRecords.VERTEX_COUNT);
        }
    }

    private void write(Buffer uniform, Matrix4fc viewProjection, Matrix4fc view, GameFrame game, float nearPlane,
            Vector4fc fogColor, float fogStart, float fogEnd) {
        CameraOrigin camera = CameraOrigin.of(game.eyeX(), game.eyeY(), game.eyeZ());
        FaceShade shade = game.shade();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer written = BLOCK.into(stack.malloc(SIZE_BYTES))
                    .putMat4(PROJ_VIEW, viewProjection)
                    .putMat4(VIEW, view)
                    .putVec4(FOG_COLOR, fogColor)
                    .putIVec3(CAMERA_BLOCK_POS, camera.blockX(), camera.blockY(), camera.blockZ())
                    .putVec3(CAMERA_OFFSET, camera.offsetX(), camera.offsetY(), camera.offsetZ())
                    .putFloat(SHADE_DOWN, shade.down())
                    .putFloat(SHADE_UP, shade.up())
                    .putFloat(SHADE_NORTH, shade.north())
                    .putFloat(SHADE_SOUTH, shade.south())
                    .putFloat(SHADE_WEST, shade.west())
                    .putFloat(SHADE_EAST, shade.east())
                    .putFloat(NEAR_PLANE, nearPlane)
                    .putFloat(FOG_START, fogStart)
                    .putFloat(FOG_END, fogEnd)
                    .get();
            gpu.write(uniform, START_OF_BUFFER, written);
        }
    }

    private void closeRecords() {
        if (texels != null) {
            texels.close();
            texels = null;
        }
        if (records != null) {
            records.close();
            records = null;
        }
    }

    private static PipelineSpec.Builder pipeline(Location location, DepthConvention depth, Gpu gpu,
            Format colorFormat) {
        PipelineSpec.Builder builder = PipelineSpec.builder(location, SHADER, SHADER)
                .withBinding(Binding.uniform(BLOCK.getName()))
                .withBinding(Binding.texel(RECORDS, TEXEL_FORMAT))
                .withBinding(Binding.sampled(LIGHTMAP))
                .withDefine("BOX_VERTICES", BoxRecords.VERTEX_COUNT)
                .withDefine("BOX_TEXELS", BoxRecords.TEXELS)
                .withDefine("BOX_EMISSIVE", BoxRecords.EMISSIVE)
                .withColorTarget(colorFormat, Blend.TRANSLUCENT, true)
                .withDepthTest(depth.compare(), true);
        return gpu.getCapabilities().isLightmapHalfTexel() ? builder.withDefine("LIGHTMAP_HALF_TEXEL") : builder;
    }
}
