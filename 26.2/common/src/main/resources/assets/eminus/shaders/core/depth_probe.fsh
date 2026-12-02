#version 330

layout(std140) uniform Probe {
    float ProbeDepth;
};

out vec4 fragColor;

#moj_import <eminus:core/depth_probe.fsh.glsl>
