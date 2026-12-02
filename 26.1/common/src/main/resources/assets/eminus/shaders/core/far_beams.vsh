#version 330

#moj_import <eminus:far_beams.glsl>

uniform usamplerBuffer EminusBeamRecords;

#moj_import <eminus:far_beam_prism.glsl>

out vec4 vertexColor;

#moj_import <eminus:core/far_beams.vsh.glsl>
