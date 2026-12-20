package com.eminus.client.render.far;

import java.util.List;
import java.util.stream.Stream;

import com.eminus.client.render.beam.BeamPass;
import com.eminus.gpu.pipeline.Binding;

public final class PackBindings {
    public static final List<Binding> ALL = Stream.concat(FarQuads.PACK_BINDINGS.stream(),
            BeamPass.PACK_BINDINGS.stream()).distinct().toList();

    private PackBindings() {
    }
}
