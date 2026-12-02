#ifndef EMINUS_CORE_FAR_COMPOSITE_FSH_GLSL
#define EMINUS_CORE_FAR_COMPOSITE_FSH_GLSL

float linear_fog_value(float vertexDistance, float start, float end) {
    if (vertexDistance <= start) {
        return 0.0;
    }
    if (vertexDistance >= end) {
        return 1.0;
    }

    return (vertexDistance - start) / (end - start);
}

void main() {
    float depth = texture(FarDepth, screenUV).r;
    vec4 far = texture(FarColor, screenUV);
    if (!NEARER(depth, FARTHEST) || far.a == 0.0) {
        discard;
    }

    vec3 position = far_unproject(FarInverse, screenUV, depth);
    float fade = linear_fog_value(length(position.xz), FadeStart, FadeEnd);
    if (fade >= 1.0) {
        discard;
    }

    float gameZ = far_reproject(Reproject, screenUV, depth);
    if (!far_finite(gameZ) || !far_finite(position)) {
        discard;
    }

    float distance = length(position);
    float fog = distance <= FogReach
            ? linear_fog_value(distance, GameFogStart, GameFogEnd)
            : linear_fog_value(distance, FogStart, FogEnd);

    gl_FragDepth = clamp(FARTHER(gameZ, DepthBias), 0.0, 1.0);
    float coverage = far.a * (1.0 - fade);
    fragColor = vec4(mix(far.rgb, FogColor.rgb * far.a, fog * FogColor.a) * (1.0 - fade), coverage);
}

#endif
