package com.eminus.compat.iris.program;

import java.util.List;
import java.util.function.UnaryOperator;

import com.eminus.compat.iris.source.PackSources;
import com.eminus.model.PackBlocks;
import com.eminus.render.far.client.FarDraw;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;

import org.jspecify.annotations.Nullable;

public interface PackPath {
    String getFile();

    boolean isDistantHorizons();

    PackSlot getTranslucentSlot();

    @Nullable PackBlocks getPackBlocks(IrisRenderingPipeline pipeline);

    @Nullable Source getSource(PackProgram.Kind kind);

    static String header(String ours) {
        return PackSources.header(preprocessed(ours));
    }

    static String preprocessed(String source) {
        return JcppProcessor.glslPreprocessSource(source, List.of());
    }

    record Source(String programName, String file, UnaryOperator<String> fragment,
            @Nullable UnaryOperator<String> vertex, FarDraw.PackVertex vertexStage, Cutout cutout,
            boolean isFollowingGameBlend) {
    }

    enum Cutout {
        OURS,
        IRIS,
        PACK
    }
}
