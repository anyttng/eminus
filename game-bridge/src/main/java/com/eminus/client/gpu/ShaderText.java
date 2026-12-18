package com.eminus.client.gpu;

import java.io.IOException;
import java.util.Optional;

import com.eminus.Eminus;
import com.eminus.client.gpu.opengl.GameHandles;
import com.eminus.client.gpu.opengl.GlslSource;
import com.eminus.gpu.Location;
import com.eminus.gpu.ShaderSources;
import com.eminus.gpu.pipeline.PipelineSpec;

import org.jspecify.annotations.Nullable;

public final class ShaderText {
    public static final String VERTEX_EXTENSION = ".vsh";
    public static final String FRAGMENT_EXTENSION = ".fsh";

    private static final String SHADER_FOLDER = "shaders/";
    private static final String INCLUDE_FOLDER = "shaders/include/";

    private ShaderText() {
    }

    public static @Nullable ShaderSources read(PipelineSpec spec, boolean isVertexIndexAliased) {
        try {
            return new ShaderSources(compose(spec, spec.vertexShader(), VERTEX_EXTENSION, isVertexIndexAliased),
                    compose(spec, spec.fragmentShader(), FRAGMENT_EXTENSION, isVertexIndexAliased));
        } catch (IOException | RuntimeException refused) {
            logRefusal(spec, refused);
            return null;
        }
    }

    public static void logRefusal(PipelineSpec spec, Exception refused) {
        Eminus.LOGGER.error("Shaders of {} could not be read: {}", spec.location(), refused.toString());
    }

    private static String compose(PipelineSpec spec, Location shader, String extension, boolean isVertexIndexAliased)
            throws IOException {
        return GlslSource.compose(read(shader.withPrefix(SHADER_FOLDER).withSuffix(extension)), spec.defines(),
                isVertexIndexAliased, ShaderText::includeSource);
    }

    private static Optional<String> includeSource(Location include) {
        try {
            return GameHandles.resource(include.withPrefix(INCLUDE_FOLDER));
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }

    private static String read(Location file) throws IOException {
        return GameHandles.resource(file).orElseThrow(() -> new IOException("No resource " + file));
    }
}
