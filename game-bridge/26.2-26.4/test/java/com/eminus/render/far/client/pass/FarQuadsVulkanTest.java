package com.eminus.render.far.client.pass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Location;
import com.eminus.gpu.client.opengl.GlslSource;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.model.port.VariantDraw;
import com.eminus.render.backend.DepthConvention;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.util.shaderc.Shaderc;

class FarQuadsVulkanTest {
    private static final Location PIPELINE = new Location("eminus", "test");
    private static final Capabilities VULKAN = new Capabilities("Vulkan", true, true, false, true, true, true, true,
            Long.MAX_VALUE, OptionalLong.empty(), OptionalLong.empty());
    private static final int GAME_VULKAN_VERSION = 4202496;
    private static final String NO_ERROR = "";

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theOpaqueLodFragmentsCompileForVulkan(boolean isReversed) {
        DepthConvention depth = DepthConvention.of(true, isReversed);
        for (PipelineSpec.Builder pass : List.of(
                FarQuads.solidPipeline(PIPELINE, VULKAN, VariantDraw.NEXT_INT),
                FarQuads.pipeline(PIPELINE, VULKAN, VariantDraw.NEXT_INT).withDefine("NEAR_SECTIONS"))) {
            assertEquals(NO_ERROR, compileError(OpaquePass.target(pass, depth)));
        }
    }

    private static String compileError(PipelineSpec spec) {
        String text = GlslSource.compose(read("shaders/" + spec.fragmentShader().path() + ".fsh", "eminus").orElseThrow(),
                spec.defines(), false,
                include -> read("shaders/include/" + include.path(), include.namespace()));
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, GAME_VULKAN_VERSION);
        Shaderc.shaderc_compile_options_set_auto_bind_uniforms(options, true);
        Shaderc.shaderc_compile_options_set_auto_map_locations(options, true);
        long result = Shaderc.shaderc_compile_into_spv(compiler, text, Shaderc.shaderc_fragment_shader,
                spec.fragmentShader().path(), "main", options);
        try {
            return Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success
                    ? NO_ERROR : Shaderc.shaderc_result_get_error_message(result);
        } finally {
            Shaderc.shaderc_result_release(result);
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    private static Optional<String> read(String path, String namespace) {
        try (InputStream resource = FarQuadsVulkanTest.class.getResourceAsStream("/assets/" + namespace + "/" + path)) {
            return resource == null ? Optional.empty()
                    : Optional.of(new String(resource.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
