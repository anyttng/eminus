package com.eminus.compat.iris.program;

import java.util.EnumMap;
import java.util.Map;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.jspecify.annotations.Nullable;

public final class PackFramebuffers {
    private static final boolean IS_TRANSLUCENT = true;
    private static final boolean IS_OPAQUE = false;

    private final IrisRenderingPipeline pipeline;
    private final Map<PackProgram.Kind, RenderFramebuffer> created = new EnumMap<>(PackProgram.Kind.class);

    public PackFramebuffers(IrisRenderingPipeline pipeline) {
        this.pipeline = pipeline;
    }

    public RenderFramebuffer of(PackProgram.Kind kind, ProgramSource source) {
        return created.computeIfAbsent(shared(kind), shared -> switch (shared) {
            case OPAQUE, BEAM -> pipeline.createDHFramebuffer(source, IS_OPAQUE);
            case TRANSLUCENT, BEAM_GLOW -> pipeline.createDHFramebuffer(source, IS_TRANSLUCENT);
            case SHADOW, SHADOW_TRANSLUCENT -> pipeline.createDHFramebufferShadow(source);
        });
    }

    @Nullable public RenderFramebuffer get(PackProgram.Kind kind) {
        return created.get(shared(kind));
    }

    public void destroy() {
        created.values().forEach(RenderFramebuffer::destroy);
        created.clear();
    }

    private static PackProgram.Kind shared(PackProgram.Kind kind) {
        return kind == PackProgram.Kind.SHADOW_TRANSLUCENT ? PackProgram.Kind.SHADOW : kind;
    }
}
