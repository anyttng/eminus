package com.eminus.compat.iris.dh;

import java.util.Optional;
import java.util.function.ToIntFunction;

import com.eminus.client.render.far.FarDraw;
import com.eminus.compat.iris.PackPath;
import com.eminus.compat.iris.PackProgram;
import com.eminus.compat.iris.PackSlot;
import com.eminus.compat.iris.PackSources;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;

import net.minecraft.world.level.block.state.BlockState;

import it.unimi.dsi.fastutil.ints.IntSet;

import org.jspecify.annotations.Nullable;

public final class DhPath implements PackPath {
    private static final String PROGRAM_PREFIX = "eminus_";
    private static final String FILE_ROOT = "/";
    private static final boolean IS_SHADOW_UNLESS_DISABLED = true;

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
    public ToIntFunction<BlockState> blockIds(IrisRenderingPipeline pipeline,
            @Nullable ToIntFunction<BlockState> rendered) {
        return DhMaterials.CLASSES;
    }

    @Override
    public IntSet getMovedIds() {
        return IntSet.of();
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
