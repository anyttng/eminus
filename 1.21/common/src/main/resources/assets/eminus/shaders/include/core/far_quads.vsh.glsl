#ifndef EMINUS_CORE_FAR_QUADS_VSH_GLSL
#define EMINUS_CORE_FAR_QUADS_VSH_GLSL

const int LIGHT_STEP = 16;
const vec4 CULLED_POSITION = vec4(2.0, 2.0, 2.0, 1.0);

void main() {
    EminusQuadVertex vertex = eminus_quad_vertex(gl_VertexIndex);
    gl_Position = vertex.culled ? CULLED_POSITION : EminusProjView * vec4(vertex.position, 1.0);

#ifdef NEAR_SECTIONS
    nearPoint = vertex.facePoint;
#endif

    faceUV = vertex.faceUV;
    atlasCell = vertex.atlasCell;
    variantInfo = ivec4(vertex.variantStart, vertex.variantCount, vertex.faceSlot, vertex.level);
    cellOrigin = vertex.cellOrigin;
    voxelPoint = vertex.voxelPoint;
    tintColor = vertex.tint;
    occlusionPoint = vec3(vertex.occlusionPoint, vertex.occlusionInner);
    occlusionSize = vertex.occlusionSize;
    occlusionWord = uvec2(vertex.occlusion, eminus_quad_flags(vertex.mainDiagonal, vertex.overlaps));
    uint unmippedFaces = uint(texelFetch(EminusModelRecords, vertex.modelId * MODEL_TEXELS + UNMIPPED_TEXEL).z);
    unmipped = eminus_field(unmippedFaces, vertex.faceSlot, 1);

    vec4 color = far_lightmap(Lightmap, ivec2(vertex.blockLight * LIGHT_STEP, vertex.skyLight * LIGHT_STEP));
    uint shades = uint(texelFetch(EminusModelRecords, vertex.modelId * MODEL_TEXELS + SHADES_TEXEL).y);
    uint shade = eminus_field(shades, vertex.faceSlot * SHADE_BITS, SHADE_BITS);
    float faceShade = shade == 0u ? EminusShadeDown
        : shade == 1u ? EminusShadeUp
        : shade == 2u ? EminusShadeNorth
        : shade == 3u ? EminusShadeSouth
        : shade == 4u ? EminusShadeWest
        : EminusShadeEast;
    color.rgb *= faceShade;
    vertexColor = color;
}

#endif
