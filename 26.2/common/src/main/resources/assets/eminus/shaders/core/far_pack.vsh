#version 330

#moj_import <eminus:far_frame.glsl>

uniform usamplerBuffer EminusQuads;
uniform usamplerBuffer EminusMeshRecords;
uniform samplerBuffer EminusModelRecords;

#moj_import <eminus:far_overlap.glsl>
#moj_import <eminus:far_vertex.glsl>

out vec2 eminus_faceUV;
out vec3 eminus_nearPoint;
out vec3 eminus_voxelPoint;
out vec3 eminus_viewPos;
out vec3 eminus_playerPos;
out vec2 eminus_lmcoord;
flat out vec3 eminus_tint;
flat out vec3 eminus_normal;
flat out ivec2 eminus_atlasCell;
flat out ivec4 eminus_variantInfo;
flat out ivec3 eminus_cellOrigin;
flat out int eminus_face;
flat out float eminus_emission;
flat out int eminus_blockId;
#ifdef DH_PROGRAM
out vec2 eminus_placedUnit;
#else
out vec3 eminus_occlusionPoint;
flat out vec2 eminus_occlusionSize;
flat out uvec2 eminus_occlusion;
#endif
#ifdef PACK_VERTEX
#moj_import <eminus:far_pack_hook.glsl>
#elif defined DH_PROGRAM
uniform sampler2D EminusAtlas;
uniform sampler2D EminusTintMask;
#endif
#ifdef PACK_SHADOW_PROGRAM
#moj_import <eminus:far_pack_inputs.glsl>

vec4 eminus_multiTexCoord0;
vec4 eminus_multiTexCoord1;
#endif
#ifndef DH_PROGRAM
out vec3 iris_vBlockPos;
flat out uvec2 iris_TexId;
#endif

#ifndef gl_VertexIndex
#define gl_VertexIndex gl_VertexID
#endif

#moj_import <eminus:far_screen_probe.glsl>
#moj_import <eminus:core/far_pack.vsh.glsl>
