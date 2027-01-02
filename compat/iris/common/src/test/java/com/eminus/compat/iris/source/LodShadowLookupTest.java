package com.eminus.compat.iris.source;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.eminus.render.far.shadow.WideShadowMaps;

import org.junit.jupiter.api.Test;

class LodShadowLookupTest {
    private static final String DIRECTIVE = "#";
    private static final String PACK_CODE = "uniform sampler2D shadowtex0;";
    private static final String CALLING = """
            #version 330 compatibility
            #extension GL_ARB_shading_language_packing : enable

            uniform sampler2D shadowtex0;

            void main() {
                float lit = eminus_lodShadow(vec3(0.0));
            }
            """;
    private static final String DECLARING_PUBLIC_NAMES = """
            #version 330 compatibility

            uniform sampler2D eminusLodShadowTex;
            uniform mat4 eminusLodShadowModelView;

            void main() {
            }
            """;

    @Test
    void aSourceThatCallsTheLookupCarriesItAfterItsDirectivesAndBeforeItsOwnCode() {
        String spliced = LodShadowLookup.splice(CALLING);
        int lookup = spliced.indexOf(LodShadowLookup.SOURCE);

        assertTrue(lookup > spliced.indexOf("#extension"), spliced);
        assertTrue(lookup < spliced.indexOf(PACK_CODE), spliced);
        assertEquals(spliced.indexOf(PackContract.LOD_SHADOW + "(vec3 scenePos)"),
                spliced.lastIndexOf(PackContract.LOD_SHADOW + "(vec3 scenePos)"), spliced);
    }

    @Test
    void aSourceThatDeclaresOnlyThePublicNamesIsReturnedUnchanged() {
        assertSame(DECLARING_PUBLIC_NAMES, LodShadowLookup.splice(DECLARING_PUBLIC_NAMES));
    }

    @Test
    void aSourceWithoutAVersionIsLeftForIrisToRefuse() {
        String noVersion = "void main() { eminus_lodShadow(vec3(0.0)); }\n";

        assertSame(noVersion, LodShadowLookup.splice(noVersion));
    }

    @Test
    void aSourceReadsTheMapWhenItCallsTheLookupOrDeclaresAPublicName() {
        assertTrue(LodShadowLookup.isNamedIn(CALLING));
        assertTrue(LodShadowLookup.isNamedIn(DECLARING_PUBLIC_NAMES));
        assertFalse(LodShadowLookup.isNamedIn("uniform sampler2D shadowtex0;\nvoid main() {\n}\n"));
    }

    @Test
    void theWideMapsAreReadThroughTheFunctionOrTheirOwnNamesAlone() {
        assertTrue(LodShadowLookup.isWideNamedIn(CALLING));
        assertTrue(LodShadowLookup.isWideNamedIn("uniform int eminusLodShadowWideCount;"));
        assertFalse(LodShadowLookup.isWideNamedIn(DECLARING_PUBLIC_NAMES));
    }

    @Test
    void theLookupDeclaresAMatrixPairForEveryWideMap() {
        for (int map = 0; map <= WideShadowMaps.MAX_COUNT; map++) {
            boolean isMap = map < WideShadowMaps.MAX_COUNT;

            assertEquals(isMap, LodShadowLookup.SOURCE.contains("uniform mat4 "
                    + PackContract.LOD_SHADOW_LOOKUP_WIDE_MODEL_VIEW + map + ";"));
            assertEquals(isMap, LodShadowLookup.SOURCE.contains("uniform mat4 "
                    + PackContract.LOD_SHADOW_LOOKUP_WIDE_PROJECTION + map + ";"));
        }
    }

    @Test
    void theLookupCarriesNoPreprocessorDirective() {
        LodShadowLookup.SOURCE.lines().forEach(line -> assertFalse(line.strip().startsWith(DIRECTIVE), line));
    }

    @Test
    void theLookupReadsOnlyItsPrivateNames() {
        for (String packName : List.of(PackContract.LOD_SHADOW_SAMPLER, PackContract.LOD_SHADOW_MODEL_VIEW,
                PackContract.LOD_SHADOW_PROJECTION, PackContract.LOD_SHADOW_DISTANCE,
                PackContract.LOD_SHADOW_WIDE_SAMPLER, PackContract.LOD_SHADOW_WIDE_COUNT,
                PackContract.LOD_SHADOW_WIDE_MODEL_VIEW, PackContract.LOD_SHADOW_WIDE_PROJECTION)) {
            assertFalse(LodShadowLookup.SOURCE.contains(packName), packName);
        }
    }
}
