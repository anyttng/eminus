#version 330
#extension GL_ARB_separate_shader_objects : require

#include <eminus:far_lightmap.glsl>
#include <eminus:far_boxes.glsl>

uniform usamplerBuffer BoxRecords;
uniform sampler2D Lightmap;

layout(location = 0) out vec4 vertexColor;
layout(location = 1) out vec3 eyePoint;

#include <eminus:core/far_boxes.vsh.glsl>
