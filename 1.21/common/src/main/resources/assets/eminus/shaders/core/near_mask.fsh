#version 330

layout(std140) uniform Mask {
    mat4 GameToFar;
    float DepthBias;
};

#moj_import <eminus:far_depth.glsl>

uniform sampler2D GameDepth;

#moj_import <eminus:core/near_mask.fsh.glsl>
