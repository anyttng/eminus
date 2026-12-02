#version 330

out vec2 screenUV;

#ifndef gl_VertexIndex
#define gl_VertexIndex gl_VertexID
#endif

#moj_import <eminus:core/far_composite.vsh.glsl>
