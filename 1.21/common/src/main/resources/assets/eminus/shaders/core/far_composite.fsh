#version 330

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

#moj_import <eminus:far_depth.glsl>

uniform sampler2D FarColor;
uniform sampler2D FarDepth;

in vec2 screenUV;

out vec4 fragColor;

#moj_import <eminus:core/far_composite.fsh.glsl>
