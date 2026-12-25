#ifndef EMINUS_FAR_OVERLAP_GLSL
#define EMINUS_FAR_OVERLAP_GLSL

// A translucent face never overlaps, and neither the shadow nor the occluder depth fights over an edge.
#if !defined SHADOW_PASS && !defined TRANSLUCENT_PASS && !defined DEPTH_ONLY
#define EMINUS_OVERLAP_PASS
#endif

const uint EMINUS_MAIN_DIAGONAL_FLAG = 1u;
const uint EMINUS_OVERLAPS_FLAG = 2u;
const float EMINUS_EDGE_ERROR = 1.0e-6;
const float EMINUS_LARGEST_PUSH = 0.5;
const float EMINUS_VERTICAL_SHARE = 1.0;
const float EMINUS_X_SHARE = 1.25;
const float EMINUS_Z_SHARE = 1.5;

uint eminus_quad_flags(bool mainDiagonal, bool overlaps) {
    return (mainDiagonal ? EMINUS_MAIN_DIAGONAL_FLAG : 0u) | (overlaps ? EMINUS_OVERLAPS_FLAG : 0u);
}

bool eminus_past_edge(vec2 point, vec2 size) {
    return point != clamp(point, -EMINUS_EDGE_ERROR * size, (1.0 + EMINUS_EDGE_ERROR) * size);
}

// Level with the face it overlaps, the strip past a face's own edge would win or lose by rounding, anew every frame.
float eminus_overlap_push(bool isPastEdge, int face, float depth, float farthest, float slope) {
    if (!isPastEdge) {
        return 0.0;
    }

    float share = face < 2 ? EMINUS_VERTICAL_SHARE : (face < 4 ? EMINUS_Z_SHARE : EMINUS_X_SHARE);
    return min(share * slope, EMINUS_LARGEST_PUSH * abs(farthest - depth));
}

#endif
