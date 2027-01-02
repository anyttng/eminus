package com.eminus.compat.iris.contract;

import java.util.List;

import com.eminus.compat.iris.source.PackContract;
import com.eminus.compat.iris.source.PackSources;

import org.jspecify.annotations.Nullable;

final class ContractSources {
    static final String MAIN = "void main() {\n    " + PackContract.FUNCTION + "(eminus_fragment());\n}\n";
    static final String BEAM_MAIN = "void main() {\n    " + PackContract.BEAM_FUNCTION + "(eminus_beam());\n}\n";

    private static final String NO_MAIN = "";

    private ContractSources() {
    }

    static List<String> candidates(String hasFile, @Nullable String folder) {
        return folder == null || folder.isEmpty() ? List.of(PackContract.ROOT + hasFile)
                : List.of(PackContract.ROOT + folder + PackContract.ROOT + hasFile, PackContract.ROOT + hasFile);
    }

    static String splice(String packSource, String header) {
        return PackSources.insert(packSource, header, MAIN);
    }

    static String spliceBeam(String packSource, String header) {
        return PackSources.insert(packSource, header, BEAM_MAIN);
    }

    static String spliceVertex(String packSource, String header) {
        return PackSources.insert(packSource, header, NO_MAIN);
    }

    enum ShadowSource {
        FILE,
        PACK_PROGRAM,
        NONE
    }

    static ShadowSource shadowSource(boolean hasFile, boolean hasPackProgram) {
        if (hasFile) {
            return ShadowSource.FILE;
        }
        return hasPackProgram ? ShadowSource.PACK_PROGRAM : ShadowSource.NONE;
    }

    static String spliceShadowFragment(String packSource, String header) {
        return PackSources.spliceFragmentProgram(ShadowProgramSources.fragment(packSource), header);
    }

    static String spliceShadowVertex(String packSource, String header) {
        ShadowProgramSources.Vertex vertex = ShadowProgramSources.vertex(packSource);
        return PackSources.spliceVertexProgram(vertex.source(), vertex.inputs() + header);
    }
}
