#version 330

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

#if defined(IN_FRONT_OF_OPAQUE) || defined(BEHIND_FRONT)
#moj_import <eminus:far_depth.glsl>
#endif

#ifdef IN_FRONT_OF_OPAQUE
uniform sampler2D EminusOpaqueDepth;
#endif

#ifdef BEHIND_FRONT
uniform sampler2D EminusFrontDepth;
#endif

out vec4 fragColor;

#moj_import <eminus:core/far_quads.fsh.glsl>
