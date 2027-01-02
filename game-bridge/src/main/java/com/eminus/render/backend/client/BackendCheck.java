package com.eminus.render.backend.client;

import java.util.EnumSet;
import java.util.OptionalDouble;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Location;
import com.eminus.gpu.Std140;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Binding;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.render.backend.BackendLimitation;
import com.eminus.render.backend.BackendSupport;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.client.pass.CompositePass;

import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;

public final class BackendCheck {
    public static final Format DEPTH_FORMAT = Format.D32_FLOAT;
    public static final Std140.Block BLOCK = Std140.block("Probe");

    private static final Std140.Member DEPTH = BLOCK.add(Std140.Type.FLOAT, "ProbeDepth");
    private static final int UNIFORM_SIZE_BYTES = BLOCK.sealSizeBytes();

    private static final Location PROBE_PIPELINE = new Location(Eminus.MODID, "depth_probe");
    private static final Location PROBE_SHADER = new Location(Eminus.MODID, "core/depth_probe");
    private static final String COLOR_LABEL = "eminus-probe-color";
    private static final String DEPTH_LABEL = "eminus-probe-depth";
    private static final String PASS_LABEL = "eminus-probe-pass";
    private static final String UNIFORM_LABEL = "eminus-probe-uniform";
    private static final Format COLOR_FORMAT = Format.RGBA8_UNORM;
    private static final Vector4fc CLEAR_COLOR = new Vector4f();
    private static final Set<TextureUsage> TARGET_USAGE = EnumSet.of(TextureUsage.ATTACHMENT);
    private static final Set<BufferUsage> UNIFORM_USAGE = EnumSet.of(BufferUsage.UNIFORM);
    private static final int PROBE_SIDE_PIXELS = 1;
    private static final int PROBE_MIP_COUNT = 1;
    private static final int PROBE_VERTEX_COUNT = 3;
    private static final float PROBE_DEPTH = 0.5F;

    private BackendCheck() {
    }

    public static BackendSupport run(Gpu gpu, long arenaBytes) {
        gpu.assertRenderThread();
        Capabilities capabilities = gpu.getCapabilities();
        DepthConvention depth = DepthConvention.of(capabilities.isDepthZeroToOne(), capabilities.isDepthReversed());

        if (arenaBytes <= 0) {
            return refuse(BackendLimitation.ARENA_MINIMUM, depth);
        }

        if (arenaBytes > capabilities.maxAllocationBytes()) {
            return refuse(BackendLimitation.ARENA_MEMORY, depth);
        }

        if (!capabilities.canDrawIndirect() || !capabilities.canMultiDrawIndirect()) {
            return refuse(BackendLimitation.DRAW_INDIRECT, depth);
        }

        Pipeline probe = gpu.pipeline(probePipeline(depth));
        if (!probe.isCompiled()) {
            return refuse(BackendLimitation.FRAGMENT_DEPTH, depth);
        }

        if (!tryDraw(gpu, probe, DEPTH_FORMAT, depth)) {
            return refuse(BackendLimitation.DEPTH_TARGET, depth);
        }

        Eminus.LOGGER.info("Backend accepted: depth format {}, depth range {}, depth {}", DEPTH_FORMAT, depth.range(),
                depth.direction());
        return BackendSupport.accepted(DEPTH_FORMAT, depth);
    }

    private static BackendSupport refuse(BackendLimitation limitation, DepthConvention depth) {
        Eminus.LOGGER.warn("Renderer disabled: {}", limitation.getReason());
        return BackendSupport.refused(limitation, depth);
    }

    private static boolean tryDraw(Gpu gpu, Pipeline probe, Format format, DepthConvention convention) {
        try (Buffer uniform = probeUniform(gpu);
                Texture color = gpu.texture(COLOR_LABEL, TARGET_USAGE, COLOR_FORMAT, PROBE_SIDE_PIXELS, PROBE_SIDE_PIXELS,
                        PROBE_MIP_COUNT);
                Texture depth = gpu.texture(DEPTH_LABEL, TARGET_USAGE, format, PROBE_SIDE_PIXELS, PROBE_SIDE_PIXELS, PROBE_MIP_COUNT);
                Pass pass = gpu.pass(PassSpec.of(PASS_LABEL, color, CLEAR_COLOR)
                        .withDepth(depth, OptionalDouble.of(convention.farthest())))) {
            pass.pipeline(probe);
            pass.bind(BLOCK.getName(), uniform);
            pass.draw(PROBE_VERTEX_COUNT);
            return true;
        } catch (RuntimeException refused) {
            Eminus.LOGGER.info("Depth format {} refused: {}", format, refused.getMessage());
            return false;
        }
    }

    private static Buffer probeUniform(Gpu gpu) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return gpu.buffer(UNIFORM_LABEL, UNIFORM_USAGE,
                    BLOCK.into(stack.malloc(UNIFORM_SIZE_BYTES)).putFloat(DEPTH, PROBE_DEPTH).get());
        }
    }

    private static PipelineSpec probePipeline(DepthConvention depth) {
        return PipelineSpec.builder(PROBE_PIPELINE, CompositePass.FULL_SCREEN_SHADER, PROBE_SHADER)
                .withBinding(Binding.uniform(BLOCK.getName()))
                .withColorTarget(COLOR_FORMAT, null, true)
                .withDepthTest(depth.compare(), true)
                .build();
    }
}
