#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Mask {
    mat4 GameToFar;
    float DepthBias;
};

#include <eminus:far_depth.glsl>

uniform sampler2D GameDepth;
#ifdef SCREEN_PROBE
uniform sampler2D ScreenProbe;
#endif

#include <eminus:far_screen_probe.glsl>

#include <eminus:core/near_mask.fsh.glsl>
