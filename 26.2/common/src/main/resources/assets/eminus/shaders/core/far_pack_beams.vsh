#version 330

#moj_import <eminus:far_frame.glsl>

uniform usamplerBuffer EminusBeamRecords;

#moj_import <eminus:far_beam_prism.glsl>
#ifdef PACK_VERTEX
#moj_import <eminus:far_pack_hook.glsl>
#endif

out vec3 eminus_viewPos;
out vec3 eminus_playerPos;
out float eminus_height;
flat out vec4 eminus_color;
flat out vec3 eminus_normal;
flat out int eminus_face;
flat out vec2 eminus_lmcoord;
out vec3 iris_vBlockPos;
flat out uvec2 iris_TexId;

#ifndef gl_VertexIndex
#define gl_VertexIndex gl_VertexID
#endif

#moj_import <eminus:core/far_pack_beams.vsh.glsl>
