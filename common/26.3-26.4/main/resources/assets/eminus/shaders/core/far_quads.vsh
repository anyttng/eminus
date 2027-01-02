#version 330
#extension GL_ARB_separate_shader_objects : require

#include <eminus:far_lightmap.glsl>
#include <eminus:far_frame.glsl>

uniform usamplerBuffer EminusQuads;
uniform usamplerBuffer EminusMeshRecords;
uniform samplerBuffer EminusModelRecords;
uniform sampler2D Lightmap;

#include <eminus:far_overlap.glsl>
#include <eminus:far_vertex.glsl>

layout(location = 0) out vec2 faceUV;
layout(location = 1) out vec4 vertexColor;
layout(location = 2) flat out vec3 tintColor;
layout(location = 3) flat out ivec2 atlasCell;
layout(location = 5) flat out ivec4 variantInfo;
layout(location = 6) flat out ivec3 cellOrigin;
layout(location = 7) out vec3 voxelPoint;
layout(location = 8) out vec3 occlusionPoint;
layout(location = 9) flat out vec2 occlusionSize;
layout(location = 10) flat out uvec2 occlusionWord;

#ifdef NEAR_SECTIONS
layout(location = 4) out vec3 nearPoint;
#endif

invariant gl_Position;

#include <eminus:core/far_quads.vsh.glsl>
