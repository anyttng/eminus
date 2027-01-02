package com.eminus.render.far.client.pass;

import java.util.List;
import java.util.stream.Stream;

import com.eminus.beam.client.BeamPass;
import com.eminus.gpu.pipeline.Binding;

public final class PackBindings {
    public static final List<Binding> ALL = Stream.concat(FarQuads.PACK_BINDINGS.stream(),
            BeamPass.PACK_BINDINGS.stream()).distinct().toList();

    private PackBindings() {
    }
}
