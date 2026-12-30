#version 330
#extension GL_ARB_conservative_depth : enable

#moj_import <eminus:far_frame.glsl>

uniform sampler2D EminusAtlas;
#ifndef DEPTH_ALPHA
uniform sampler2D EminusTintMask;
#endif
uniform usamplerBuffer EminusModelVariants;

#moj_import <eminus:far_surface.glsl>
#moj_import <eminus:far_variant.glsl>
#moj_import <eminus:far_corners.glsl>
#moj_import <eminus:far_alpha.glsl>

in vec2 faceUV;
in vec4 vertexColor;
flat in vec3 tintColor;
flat in ivec2 atlasCell;
flat in ivec4 variantInfo;
flat in ivec3 cellOrigin;
in vec3 voxelPoint;
in vec3 occlusionPoint;
flat in vec2 occlusionSize;
flat in uvec2 occlusionWord;
flat in uint unmipped;

#ifdef NEAR_SECTIONS
uniform usamplerBuffer EminusNearSections;
in vec3 nearPoint;

#moj_import <eminus:far_near.glsl>
#endif

#moj_import <eminus:far_depth.glsl>
#moj_import <eminus:far_overlap.glsl>

#ifdef IN_FRONT_OF_OPAQUE
uniform sampler2D EminusOpaqueDepth;
#endif

#ifdef BEHIND_FRONT
uniform sampler2D EminusFrontDepth;
#endif

out vec4 fragColor;

// Without the promise the depth only moves back, the driver shades every hidden fragment.
#if defined(GL_ARB_conservative_depth) && defined(EMINUS_OVERLAP_PASS)
#ifdef DEPTH_REVERSED
layout(depth_less) out float gl_FragDepth;
#else
layout(depth_greater) out float gl_FragDepth;
#endif
#endif

#moj_import <eminus:core/far_quads.fsh.glsl>
