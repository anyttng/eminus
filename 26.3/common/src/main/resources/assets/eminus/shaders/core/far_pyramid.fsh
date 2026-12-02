#version 330
#extension GL_ARB_separate_shader_objects : require

#include <eminus:far_depth.glsl>

uniform sampler2D Source;

layout(location = 0) out vec4 fragColor;

#include <eminus:core/far_pyramid.fsh.glsl>
