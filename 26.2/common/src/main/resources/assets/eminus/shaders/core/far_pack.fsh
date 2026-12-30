#version 330

#moj_import <eminus:far_frame.glsl>

uniform sampler2D EminusAtlas;
uniform sampler2D EminusTintMask;
uniform usamplerBuffer EminusModelVariants;
uniform usamplerBuffer EminusNearSections;

#moj_import <eminus:far_surface.glsl>
#moj_import <eminus:far_variant.glsl>
#moj_import <eminus:far_near.glsl>
#moj_import <eminus:far_corners.glsl>
#moj_import <eminus:far_alpha.glsl>
#moj_import <eminus:far_overlap.glsl>
#ifdef PACK_SHADOW_PROGRAM
#moj_import <eminus:far_pack_inputs.glsl>
#endif

#ifdef EMINUS_DEPTH_REVERSED
#define EMINUS_NEARER(a, b) ((a) > (b))
#define EMINUS_FARTHER(depth, bias) ((depth) - (bias))
#define EMINUS_FARTHEST 0.0
#else
#define EMINUS_NEARER(a, b) ((a) < (b))
#define EMINUS_FARTHER(depth, bias) ((depth) + (bias))
#define EMINUS_FARTHEST 1.0
#endif

#ifdef IN_FRONT_OF_OPAQUE
uniform sampler2D EminusOpaqueDepth;
#endif

float eminus_fragment_depth() {
    return 1.0 - gl_FragCoord.z;
}

void eminus_store_depth(float depth) {
    gl_FragDepth = 1.0 - depth;
}

#ifdef BEHIND_FRONT
uniform sampler2D EminusFrontDepth;
#endif

in vec2 eminus_faceUV;
in vec3 eminus_nearPoint;
in vec3 eminus_voxelPoint;
in vec3 eminus_viewPos;
in vec3 eminus_playerPos;
in vec2 eminus_lmcoord;
flat in vec3 eminus_tint;
flat in vec3 eminus_normal;
flat in ivec2 eminus_atlasCell;
flat in ivec4 eminus_variantInfo;
flat in ivec3 eminus_cellOrigin;
flat in int eminus_face;
flat in float eminus_emission;
flat in int eminus_blockId;
#ifdef DH_PROGRAM
in vec2 eminus_placedUnit;
#else
in vec3 eminus_occlusionPoint;
flat in vec2 eminus_occlusionSize;
flat in uvec2 eminus_occlusion;
#endif

#moj_import <eminus:core/far_pack.fsh.glsl>
