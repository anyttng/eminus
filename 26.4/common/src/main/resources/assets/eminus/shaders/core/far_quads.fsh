#version 330
#extension GL_ARB_separate_shader_objects : require
#extension GL_ARB_conservative_depth : enable

#include <eminus:far_frame.glsl>

uniform sampler2D EminusAtlas;
#ifndef DEPTH_ALPHA
uniform sampler2D EminusTintMask;
#endif
uniform usamplerBuffer EminusModelVariants;

#include <eminus:far_surface.glsl>
#include <eminus:far_variant.glsl>
#include <eminus:far_corners.glsl>
#include <eminus:far_alpha.glsl>

layout(location = 0) in vec2 faceUV;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec3 tintColor;
layout(location = 3) flat in ivec2 atlasCell;
layout(location = 5) flat in ivec4 variantInfo;
layout(location = 6) flat in ivec3 cellOrigin;
layout(location = 7) in vec3 voxelPoint;
layout(location = 8) in vec3 occlusionPoint;
layout(location = 9) flat in vec2 occlusionSize;
layout(location = 10) flat in uvec2 occlusionWord;

#ifdef NEAR_SECTIONS
uniform usamplerBuffer EminusNearSections;
layout(location = 4) in vec3 nearPoint;

#include <eminus:far_near.glsl>
#endif

#include <eminus:far_depth.glsl>
#include <eminus:far_overlap.glsl>

#ifdef IN_FRONT_OF_OPAQUE
uniform sampler2D EminusOpaqueDepth;
#endif

#ifdef BEHIND_FRONT
uniform sampler2D EminusFrontDepth;
#endif

layout(location = 0) out vec4 fragColor;

// Without the promise the depth only moves back, the driver shades every hidden fragment.
#if defined(GL_ARB_conservative_depth) && defined(EMINUS_OVERLAP_PASS)
#ifdef DEPTH_REVERSED
layout(depth_less) out float gl_FragDepth;
#else
layout(depth_greater) out float gl_FragDepth;
#endif
#endif

#include <eminus:core/far_quads.fsh.glsl>
