#version 330

#moj_import <eminus:far_depth.glsl>

uniform sampler2D Source;

out vec4 fragColor;

#moj_import <eminus:core/far_pyramid.fsh.glsl>
