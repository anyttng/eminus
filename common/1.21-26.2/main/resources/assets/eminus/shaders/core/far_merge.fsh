#version 330

layout(std140) uniform Merge {
    mat4 GameInverse;
    mat4 FarInverse;
    float MergedNear;
    float MergedFar;
    float HandDepth;
};

#moj_import <eminus:far_depth.glsl>

uniform sampler2D GameDepth;
uniform sampler2D FarDepth;

out float mergedDepth;

#moj_import <eminus:core/far_merge.fsh.glsl>
