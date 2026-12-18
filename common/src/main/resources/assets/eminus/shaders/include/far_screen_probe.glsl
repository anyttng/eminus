#ifndef EMINUS_FAR_SCREEN_PROBE_GLSL
#define EMINUS_FAR_SCREEN_PROBE_GLSL
#if defined SCREEN_PROBE || defined EMINUS_SCREEN_PROBE

const float EMINUS_PROBE_POINT = 0.5;
const float EMINUS_PROBE_REACH = 2.0;
const float EMINUS_PROBE_TOLERANCE = 0.001;
const int EMINUS_PROBE_AXES = 2;
const int EMINUS_PROBE_LOW_LEFT = 0;
const int EMINUS_PROBE_LOW_RIGHT = 1;
const int EMINUS_PROBE_HIGH_LEFT = 2;
const int EMINUS_PROBE_HIGH_RIGHT = 3;
const vec4 EMINUS_PROBE_UNFIT = vec4(0.0);

vec2 eminus_probePoint(int point) {
    return vec2(point % EMINUS_PROBE_AXES == 0 ? -EMINUS_PROBE_POINT : EMINUS_PROBE_POINT,
            point < EMINUS_PROBE_AXES ? -EMINUS_PROBE_POINT : EMINUS_PROBE_POINT);
}

float eminus_probeEncode(float ndc) {
    return (ndc + EMINUS_PROBE_REACH) / (2.0 * EMINUS_PROBE_REACH);
}

#ifdef SCREEN_PROBE
float eminus_probeDecode(float depth) {
    return depth * 2.0 * EMINUS_PROBE_REACH - EMINUS_PROBE_REACH;
}

vec2 eminus_probePlaced(sampler2D probe, int point) {
    return vec2(eminus_probeDecode(texelFetch(probe, ivec2(point * EMINUS_PROBE_AXES, 0), 0).r),
            eminus_probeDecode(texelFetch(probe, ivec2(point * EMINUS_PROBE_AXES + 1, 0), 0).r));
}

vec4 eminus_probeFit(sampler2D probe) {
    vec2 lowLeft = eminus_probePlaced(probe, EMINUS_PROBE_LOW_LEFT);
    vec2 lowRight = eminus_probePlaced(probe, EMINUS_PROBE_LOW_RIGHT);
    vec2 highLeft = eminus_probePlaced(probe, EMINUS_PROBE_HIGH_LEFT);
    vec2 highRight = eminus_probePlaced(probe, EMINUS_PROBE_HIGH_RIGHT);
    vec2 scale = vec2(lowRight.x - lowLeft.x, highLeft.y - lowLeft.y) / (2.0 * EMINUS_PROBE_POINT);
    vec2 offset = lowLeft - scale * eminus_probePoint(EMINUS_PROBE_LOW_LEFT);
    vec2 predicted = offset + scale * eminus_probePoint(EMINUS_PROBE_HIGH_RIGHT);
    bool isAffine = abs(lowRight.y - lowLeft.y) < EMINUS_PROBE_TOLERANCE
            && abs(highLeft.x - lowLeft.x) < EMINUS_PROBE_TOLERANCE
            && all(lessThan(abs(highRight - predicted), vec2(EMINUS_PROBE_TOLERANCE)));
    if (!isAffine || any(lessThanEqual(scale, vec2(0.0)))) {
        return EMINUS_PROBE_UNFIT;
    }
    return vec4(scale, (offset + 1.0 - scale) * 0.5);
}
#endif

#endif
#endif
