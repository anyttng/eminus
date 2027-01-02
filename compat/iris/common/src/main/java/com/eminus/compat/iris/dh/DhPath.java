package com.eminus.compat.iris.dh;

import java.util.Optional;

import com.eminus.compat.iris.program.PackPath;
import com.eminus.compat.iris.program.PackProgram;
import com.eminus.compat.iris.program.PackSlot;
import com.eminus.compat.iris.source.PackSources;
import com.eminus.model.PackBlocks;
import com.eminus.render.far.client.FarDraw;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;

import it.unimi.dsi.fastutil.ints.IntSet;

import org.jspecify.annotations.Nullable;

public final class DhPath implements PackPath {
    private static final String PROGRAM_PREFIX = "eminus_";
    private static final String FILE_ROOT = "/";
    private static final boolean IS_SHADOW_UNLESS_DISABLED = true;
    private static final PackBlocks BLOCKS = new PackBlocks(DhMaterials.CLASSES, IntSet.of());

    private final ProgramSource terrain;
    private final ProgramSource water;
    private final @Nullable ProgramSource shadow;

    private DhPath(ProgramSource terrain, ProgramSource water, @Nullable ProgramSource shadow) {
        this.terrain = terrain;
        this.water = water;
        this.shadow = shadow;
    }

    public static @Nullable DhPath detect(ShaderPack pack, IrisRenderingPipeline pipeline, ProgramSet programSet) {
        if (!((DistantHorizonsPack) pack).eminus$isDistantHorizons()) {
            return null;
        }

        Optional<ProgramSource> terrain = pipeline.getDHTerrainShader().flatMap(ProgramSource::requireValid);
        return terrain.map(found -> new DhPath(found,
                pipeline.getDHWaterShader().flatMap(ProgramSource::requireValid).orElse(found),
                shadow(pipeline, programSet))).orElse(null);
    }

    private static @Nullable ProgramSource shadow(IrisRenderingPipeline pipeline, ProgramSet programSet) {
        if (!programSet.getPackDirectives().getShadowDirectives().isDhShadowEnabled()
                .orElse(IS_SHADOW_UNLESS_DISABLED)) {
            return null;
        }
        return pipeline.getDHShadowShader().flatMap(ProgramSource::requireValid).orElse(null);
    }

    @Override
    public String getFile() {
        return FILE_ROOT + terrain.getName();
    }

    @Override
    public boolean isDistantHorizons() {
        return true;
    }

    @Override
    public PackSlot getTranslucentSlot() {
        return PackSlot.BEFORE_NEAR_TRANSLUCENT;
    }

    @Override
    public PackBlocks getPackBlocks(IrisRenderingPipeline pipeline) {
        return BLOCKS;
    }

    @Override
    public @Nullable Source getSource(PackProgram.Kind kind) {
        return switch (kind) {
            case OPAQUE -> source(terrain);
            case TRANSLUCENT -> source(water);
            case SHADOW -> shadow == null ? null : source(shadow);
            case SHADOW_TRANSLUCENT, BEAM, BEAM_GLOW -> null;
        };
    }

    private static Source source(ProgramSource program) {
        String vertex = program.getVertexSource().orElseThrow();
        String fragment = program.getFragmentSource().orElseThrow();
        return new Source(PROGRAM_PREFIX + program.getName(), FILE_ROOT + program.getName(),
                ours -> PackSources.spliceFragmentProgram(fragment, PackPath.header(ours)),
                ours -> PackSources.spliceVertexProgram(vertex, PackPath.header(ours)), FarDraw.PackVertex.PROGRAM,
                Cutout.OURS, false);
    }
}
