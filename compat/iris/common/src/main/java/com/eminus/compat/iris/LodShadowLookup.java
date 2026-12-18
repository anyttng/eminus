package com.eminus.compat.iris;

public final class LodShadowLookup {
    static final String SOURCE = """
            uniform sampler2D %2$s;
            uniform mat4 %3$s;
            uniform mat4 %4$s;
            uniform int %5$s;

            float %1$s(vec3 scenePos) {
                if (%5$s == 0) {
                    return 1.0;
                }
                vec4 clip = %4$s * (%3$s * vec4(scenePos, 1.0));
                vec3 screen = clip.xyz / clip.w * 0.5 + 0.5;
                if (any(lessThan(screen, vec3(0.0))) || any(greaterThanEqual(screen.xy, vec2(1.0)))
                        || screen.z > 1.0) {
                    return 1.0;
                }
                ivec2 texels = textureSize(%2$s, 0);
                float casterDepth = texelFetch(%2$s, ivec2(screen.xy * vec2(texels)), 0).r;
                return screen.z <= casterDepth ? 1.0 : 0.0;
            }
            """.formatted(PackContract.LOD_SHADOW, PackContract.LOD_SHADOW_LOOKUP_SAMPLER,
            PackContract.LOD_SHADOW_LOOKUP_MODEL_VIEW, PackContract.LOD_SHADOW_LOOKUP_PROJECTION,
            PackContract.LOD_SHADOW_LOOKUP_DISTANCE);

    private static final String NO_MAIN = "";

    private LodShadowLookup() {
    }

    static boolean isNamedIn(String source) {
        return source.contains(PackContract.LOD_SHADOW) || source.contains(PackContract.LOD_SHADOW_PREFIX);
    }

    public static String splice(String source) {
        if (!source.contains(PackContract.LOD_SHADOW)) {
            return source;
        }
        try {
            return PackSources.insert(source, SOURCE, NO_MAIN);
        } catch (IllegalArgumentException noVersion) {
            return source;
        }
    }
}
