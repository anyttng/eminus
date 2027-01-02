#version 330
#extension GL_ARB_separate_shader_objects : require

#include <eminus:far_beams.glsl>

uniform usamplerBuffer EminusBeamRecords;

#include <eminus:far_beam_prism.glsl>

layout(location = 0) out vec4 vertexColor;

#include <eminus:core/far_beams.vsh.glsl>
