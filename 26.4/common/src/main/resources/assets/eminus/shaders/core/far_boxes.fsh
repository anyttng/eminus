#version 330
#extension GL_ARB_separate_shader_objects : require

#include <eminus:far_boxes.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec3 eyePoint;

layout(location = 0) out vec4 fragColor;

#include <eminus:core/far_boxes.fsh.glsl>
