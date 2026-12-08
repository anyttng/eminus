#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) out vec2 screenUV;

#include <eminus:core/far_composite.vsh.glsl>
