#ifndef EMINUS_CORE_FAR_QUADS_FSH_GLSL
#define EMINUS_CORE_FAR_QUADS_FSH_GLSL

void main() {
#ifdef EMINUS_OVERLAP_PASS
    bool isPastEdge = (occlusionWord.y & EMINUS_OVERLAPS_FLAG) != 0u
            && eminus_past_edge(occlusionPoint.xy, occlusionSize);
    gl_FragDepth = FARTHER(gl_FragCoord.z,
            eminus_overlap_push(isPastEdge, variantInfo.z, gl_FragCoord.z, FARTHEST, fwidth(gl_FragCoord.z)));
#endif
#ifdef DEPTH_ONLY
    fragColor = vec4(0.0);
    return;
#endif
    vec2 faceGradX = dFdx(faceUV);
    vec2 faceGradY = dFdy(faceUV);
#ifndef DEPTH_ALPHA
    vec2 occlusionFootprint = fwidth(occlusionPoint.xy);
#endif
#ifdef NEAR_SECTIONS
    if (eminus_in_near_section(nearPoint)) {
        discard;
    }
#endif
#ifdef IN_FRONT_OF_OPAQUE
    if (NEARER(texelFetch(EminusOpaqueDepth, ivec2(gl_FragCoord.xy), 0).r, gl_FragCoord.z)) {
        discard;
    }
#endif
#ifdef BEHIND_FRONT
    if (!NEARER(texelFetch(EminusFrontDepth, ivec2(gl_FragCoord.xy), 0).r, gl_FragCoord.z)) {
        discard;
    }
#endif

    ivec2 cell = atlasCell;
    if (variantInfo.y > 0) {
        ivec3 voxel = clamp(ivec3(floor(voxelPoint)), ivec3(0), ivec3(VOXELS_PER_SIDE - 1));
        int slot = eminus_variant_model(variantInfo.x, variantInfo.y, cellOrigin + (voxel << variantInfo.w))
                * MODEL_FACES + variantInfo.z;
        cell = ivec2(slot % EminusAtlasCells, slot / EminusAtlasCells);
    }

    bool levelZero = unmipped != 0u;
    vec4 color = (levelZero ? eminus_level_zero_surface(cell, faceUV, tintColor)
            : eminus_surface(cell, faceUV, faceGradX, faceGradY, tintColor)) * vertexColor;
#ifndef SOLID
#ifdef TRANSLUCENT_PASS
    bool kept = eminus_alpha_kept(color.a, EminusTranslucentAlphaCompare, EminusTranslucentAlphaReference);
#else
    bool kept = levelZero
            ? eminus_alpha_kept(color.a, EminusUnmippedAlphaCompare, EminusUnmippedAlphaReference)
            : eminus_alpha_kept(color.a, EminusOpaqueAlphaCompare, EminusOpaqueAlphaReference);
#endif
    if (!kept) {
        discard;
    }
#endif

#ifdef DEPTH_ALPHA
    fragColor = vec4(0.0);
#else
    color.rgb *= eminus_corner_occlusion(occlusionWord.x, occlusionPoint.xy, occlusionSize,
            (occlusionWord.y & EMINUS_MAIN_DIAGONAL_FLAG) != 0u, occlusionFootprint, occlusionPoint.z);

#ifdef FULL_COVERAGE
    fragColor = vec4(color.rgb, 1.0);
#else
    fragColor = color;
#endif
#endif
}

#endif
