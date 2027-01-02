package com.eminus.compat.iris.program;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import com.eminus.gpu.client.opengl.TextureUnitBudget;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.render.far.client.PackSpecs;

import org.junit.jupiter.api.Test;

class PackProgramUnitsTest {
    @Test
    void everyPackProgramFitsTheGameTrackedUnitsAfterTheOnesIrisReserves() {
        List<PipelineSpec> specs = PackSpecs.all();

        assertFalse(specs.isEmpty());
        for (PipelineSpec spec : specs) {
            assertDoesNotThrow(() -> TextureUnitBudget.require(spec, PackProgram.FIRST_UNIT));
        }
    }
}
