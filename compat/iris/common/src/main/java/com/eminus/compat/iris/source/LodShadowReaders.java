package com.eminus.compat.iris.source;

import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;

public final class LodShadowReaders {
    private LodShadowReaders() {
    }

    public static boolean isReadBy(ProgramSet programs) {
        return sources(programs).anyMatch(LodShadowLookup::isNamedIn);
    }

    public static boolean isWideReadBy(ProgramSet programs) {
        return sources(programs).anyMatch(LodShadowLookup::isWideNamedIn);
    }

    private static Stream<String> sources(ProgramSet programs) {
        return Stream.concat(graphicsSources(programs), computeSources(programs));
    }

    private static Stream<String> graphicsSources(ProgramSet programs) {
        Stream<ProgramSource> single = Stream.of(ProgramId.values()).map(programs::get).flatMap(Optional::stream);
        Stream<ProgramSource> arrays = Stream.of(ProgramArrayId.values()).flatMap(id -> Stream.of(programs.getComposite(id)));
        return Stream.concat(single, arrays).filter(Objects::nonNull).flatMap(LodShadowReaders::stages);
    }

    private static Stream<String> stages(ProgramSource source) {
        return Stream.of(source.getVertexSource(), source.getGeometrySource(), source.getTessControlSource(),
                source.getTessEvalSource(), source.getFragmentSource()).flatMap(Optional::stream);
    }

    private static Stream<String> computeSources(ProgramSet programs) {
        Stream<ComputeSource> passes = Stream.of(ProgramArrayId.values())
                .flatMap(id -> Stream.of(programs.getCompute(id)))
                .filter(Objects::nonNull)
                .flatMap(Stream::of);
        return Stream.of(Stream.of(programs.getSetup()), Stream.of(programs.getShadowCompute()),
                        Stream.of(programs.getFinalCompute()), passes)
                .flatMap(sources -> sources)
                .filter(Objects::nonNull)
                .map(ComputeSource::getSource)
                .flatMap(Optional::stream);
    }
}
