#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Merge {
    mat4 GameInverse;
    mat4 FarInverse;
    float MergedNear;
    float MergedFar;
    float HandDepth;
};

#include <eminus:far_depth.glsl>

uniform sampler2D GameDepth;
uniform sampler2D FarDepth;

layout(location = 0) out float mergedDepth;

#include <eminus:core/far_merge.fsh.glsl>
