#ifndef EMINUS_CORE_NEAR_MASK_FSH_GLSL
#define EMINUS_CORE_NEAR_MASK_FSH_GLSL

void main() {
    ivec2 texel = ivec2(gl_FragCoord.xy);
    ivec2 size = textureSize(GameDepth, 0);
    vec2 uv = (vec2(texel) + 0.5) / vec2(size);
#ifdef SCREEN_PROBE
    vec4 fit = eminus_probeFit(ScreenProbe);
    if (fit == EMINUS_PROBE_UNFIT) {
        discard;
    }
    ivec2 drawn = ivec2(floor((uv * fit.xy + fit.zw) * vec2(size)));
    if (any(lessThan(drawn, ivec2(0))) || any(greaterThanEqual(drawn, size))) {
        discard;
    }
#else
    ivec2 drawn = texel;
#endif
    float game = texelFetch(GameDepth, drawn, 0).r;
    if (!NEARER(game, FARTHEST)) {
        discard;
    }

    gl_FragDepth = far_mask_depth(GameToFar, uv, game, DepthBias, NEAREST);
}

#endif
