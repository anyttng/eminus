package com.eminus.compat.iris.program;

import java.util.Map;

import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.shaderpack.texture.TextureStage;

import org.jspecify.annotations.Nullable;

final class TerrainPatch {
    static Map<PatchShaderType, String> patch(String name, @Nullable String vertex, String fragment,
            IrisRenderingPipeline pipeline) {
        return TransformPatcher.patchDHTerrain(name, vertex, null, null, null, fragment, pipeline.getTextureMap(),
                pipeline.getTextureOverrides(TextureStage.GBUFFERS_AND_SHADOW));
    }

    private TerrainPatch() {
    }
}
