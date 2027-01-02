#version 330

#moj_import <eminus:far_boxes.glsl>

in vec4 vertexColor;
in vec3 eyePoint;

out vec4 fragColor;

#moj_import <eminus:core/far_boxes.fsh.glsl>
