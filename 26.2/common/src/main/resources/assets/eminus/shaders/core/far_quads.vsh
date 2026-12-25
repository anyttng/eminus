#version 330

#moj_import <eminus:far_lightmap.glsl>
#moj_import <eminus:far_frame.glsl>

uniform usamplerBuffer EminusQuads;
uniform usamplerBuffer EminusMeshRecords;
uniform samplerBuffer EminusModelRecords;
uniform sampler2D Lightmap;

#moj_import <eminus:far_overlap.glsl>
#moj_import <eminus:far_vertex.glsl>

out vec2 faceUV;
out vec4 vertexColor;
flat out vec3 tintColor;
flat out ivec2 atlasCell;
flat out ivec4 variantInfo;
flat out ivec3 cellOrigin;
out vec3 voxelPoint;
out vec3 occlusionPoint;
flat out vec2 occlusionSize;
flat out uvec2 occlusionWord;

#ifdef NEAR_SECTIONS
out vec3 nearPoint;
#endif

invariant gl_Position;

#ifndef gl_VertexIndex
#define gl_VertexIndex gl_VertexID
#endif

#moj_import <eminus:core/far_quads.vsh.glsl>
