#version 330

#moj_import <eminus:far_lightmap.glsl>
#moj_import <eminus:far_boxes.glsl>

uniform usamplerBuffer BoxRecords;
uniform sampler2D Lightmap;

out vec4 vertexColor;
out vec3 eyePoint;

#ifndef gl_VertexIndex
#define gl_VertexIndex gl_VertexID
#endif

#moj_import <eminus:core/far_boxes.vsh.glsl>
