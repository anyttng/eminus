package com.eminus.compat.iris.source;

public final class LodShadowLookup {
    static final String SOURCE = """
            uniform sampler2D %2$s;
            uniform mat4 %3$s;
            uniform mat4 %4$s;
            uniform int %5$s;
            uniform sampler2D %6$s;
            uniform int %7$s;
            uniform mat4 %8$s0;
            uniform mat4 %8$s1;
            uniform mat4 %8$s2;
            uniform mat4 %8$s3;
            uniform mat4 %9$s0;
            uniform mat4 %9$s1;
            uniform mat4 %9$s2;
            uniform mat4 %9$s3;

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

            bool %1$sHolds(mat4 modelView, mat4 projection, float sideTexels, vec3 scenePos, vec3 normal,
                    out vec3 screen) {
                float texelBlocks = 2.0 / (projection[0][0] * sideTexels);
                vec4 clip = projection * (modelView * vec4(scenePos + normal * texelBlocks, 1.0));
                screen = clip.xyz * 0.5 + 0.5;
                return all(greaterThanEqual(screen, vec3(0.0))) && all(lessThan(screen.xy, vec2(1.0)))
                        && screen.z <= 1.0;
            }

            float %1$s(vec3 scenePos, vec3 normal) {
                if (%5$s == 0) {
                    return 1.0;
                }
                vec3 screen;
                int side = textureSize(%2$s, 0).x;
                if (%1$sHolds(%3$s, %4$s, float(side), scenePos, normal, screen)) {
                    return screen.z <= texelFetch(%2$s, ivec2(screen.xy * float(side)), 0).r ? 1.0 : 0.0;
                }
                side = textureSize(%6$s, 0).y;
                int map = -1;
                if (%7$s > 0 && %1$sHolds(%8$s0, %9$s0, float(side), scenePos, normal, screen)) {
                    map = 0;
                } else if (%7$s > 1 && %1$sHolds(%8$s1, %9$s1, float(side), scenePos, normal, screen)) {
                    map = 1;
                } else if (%7$s > 2 && %1$sHolds(%8$s2, %9$s2, float(side), scenePos, normal, screen)) {
                    map = 2;
                } else if (%7$s > 3 && %1$sHolds(%8$s3, %9$s3, float(side), scenePos, normal, screen)) {
                    map = 3;
                }
                if (map < 0) {
                    return 1.0;
                }
                ivec2 texel = ivec2(screen.xy * float(side)) + ivec2(map * side, 0);
                return screen.z <= texelFetch(%6$s, texel, 0).r ? 1.0 : 0.0;
            }
            """.formatted(PackContract.LOD_SHADOW, PackContract.LOD_SHADOW_LOOKUP_SAMPLER,
            PackContract.LOD_SHADOW_LOOKUP_MODEL_VIEW, PackContract.LOD_SHADOW_LOOKUP_PROJECTION,
            PackContract.LOD_SHADOW_LOOKUP_DISTANCE, PackContract.LOD_SHADOW_LOOKUP_WIDE_SAMPLER,
            PackContract.LOD_SHADOW_LOOKUP_WIDE_COUNT, PackContract.LOD_SHADOW_LOOKUP_WIDE_MODEL_VIEW,
            PackContract.LOD_SHADOW_LOOKUP_WIDE_PROJECTION);

    private static final String NO_MAIN = "";

    private LodShadowLookup() {
    }

    static boolean isNamedIn(String source) {
        return source.contains(PackContract.LOD_SHADOW) || source.contains(PackContract.LOD_SHADOW_PREFIX);
    }

    static boolean isWideNamedIn(String source) {
        return source.contains(PackContract.LOD_SHADOW) || source.contains(PackContract.LOD_SHADOW_WIDE_PREFIX);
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
