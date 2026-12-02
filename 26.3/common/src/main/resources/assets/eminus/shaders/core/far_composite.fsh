#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Composite {
    mat4 Reproject;
    mat4 FarInverse;
    vec4 FogColor;
    float GameFogStart;
    float GameFogEnd;
    float FogReach;
    float FogStart;
    float FogEnd;
    float FadeStart;
    float FadeEnd;
    float DepthBias;
};

#include <eminus:far_depth.glsl>

uniform sampler2D FarColor;
uniform sampler2D FarDepth;

layout(location = 0) in vec2 screenUV;

layout(location = 0) out vec4 fragColor;

#include <eminus:core/far_composite.fsh.glsl>
