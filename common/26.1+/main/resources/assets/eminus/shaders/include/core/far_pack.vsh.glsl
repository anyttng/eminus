#ifndef EMINUS_CORE_FAR_PACK_VSH_GLSL
#define EMINUS_CORE_FAR_PACK_VSH_GLSL

const vec4 EMINUS_CULLED_POSITION = vec4(2.0, 2.0, 2.0, 1.0);
const vec3 EMINUS_BLADE_NORMAL = vec3(0.0, 1.0, 0.0);
const float EMINUS_LIGHT_LEVELS = 16.0;
const float EMINUS_LIGHT_CENTER = 0.5;
const int EMINUS_LAST_AXIS_FACE = 5;
const int EMINUS_FIRST_SIDE_FACE = 2;
const int EMINUS_FIRST_TOP_CORNER = 2;
#ifdef SHADOW_PASS
const bool EMINUS_SHADOW_PASS = true;
#else
const bool EMINUS_SHADOW_PASS = false;
#endif
#ifdef STILL
const bool EMINUS_ANIMATED = false;
#else
const bool EMINUS_ANIMATED = true;
#endif
const int EMINUS_NO_BLOCK_ID = -1;
const int EMINUS_ANIMATED_LEVEL = 0;

#ifdef DH_PROGRAM
bool eminus_culled;

vec4 eminus_faceColor(ivec2 atlasCell, vec3 tint) {
    vec4 color = texelFetch(EminusAtlas, atlasCell, EminusAtlasMeanLevel);
    color.rgb *= mix(vec3(1.0), tint, texelFetch(EminusTintMask, atlasCell, EminusAtlasMeanLevel).r);
#ifdef FULL_COVERAGE
    color.a = 1.0;
#endif
    return color;
}

void eminus_cull() {
    if (eminus_culled) {
        gl_Position = EMINUS_CULLED_POSITION;
    }
}
#endif

void eminus_vertex() {
    EminusQuadVertex vertex = eminus_quad_vertex(gl_VertexIndex);
    vec3 position = vertex.position;
    vec2 lmcoord = (vec2(vertex.blockLight, vertex.skyLight) + EMINUS_LIGHT_CENTER) / EMINUS_LIGHT_LEVELS;
    int blockId = int(texelFetch(EminusModelRecords,vertex.modelId * MODEL_TEXELS + PACK_ID_TEXEL).x);
#ifdef PACK_VERTEX
    bool animated = EMINUS_ANIMATED && vertex.level == EMINUS_ANIMATED_LEVEL;
    bool top = animated && vertex.face >= EMINUS_FIRST_SIDE_FACE
            && gl_VertexIndex % EMINUS_CORNERS_PER_QUAD >= EMINUS_FIRST_TOP_CORNER;
    EminusVertex hooked = EminusVertex(position, animated ? blockId : EMINUS_NO_BLOCK_ID, vertex.face,
            animated && vertex.face >= FIRST_BLADE_FACE, top, lmcoord, vertex.level, EMINUS_SHADOW_PASS);
    vec4 clipPosition = eminus_vertexPosition(hooked);
    position = hooked.playerPos;
    gl_Position = vertex.culled ? EMINUS_CULLED_POSITION : clipPosition;
#elif !defined DH_PROGRAM
    gl_Position = vertex.culled ? EMINUS_CULLED_POSITION : EminusProjView * vec4(position, 1.0);
#endif
#ifdef SHADOW_ZERO_TO_ONE
    // The remap Iris gives a patched shadow program, so a pack's -1..1 shadow clip lands where its lookups read.
    gl_Position.z = 0.5 * (gl_Position.z + gl_Position.w);
#endif

    eminus_lmcoord = lmcoord;
    eminus_blockId = blockId;
    eminus_faceUV = vertex.faceUV;
#ifdef DH_PROGRAM
    eminus_placedUnit = vertex.placedUnit;
#endif
    eminus_nearPoint = vertex.facePoint;
    eminus_voxelPoint = vertex.voxelPoint;
    eminus_viewPos = (EminusView * vec4(position, 1.0)).xyz;
    eminus_playerPos = position;
    eminus_tint = vertex.tint;
    vec3 normal = vertex.face < FIRST_BLADE_FACE ? eminus_face_normal(vertex.face) : EMINUS_BLADE_NORMAL;
#ifdef DH_PROGRAM
    eminus_normal = mat3(EminusView) * normal;
#else
    eminus_normal = mat3(EminusView) * (vertex.face < FIRST_BLADE_FACE ? normal : vertex.bladeNormal);
#endif
    eminus_atlasCell = vertex.atlasCell;
    eminus_variantInfo = ivec4(vertex.variantStart, vertex.variantCount, vertex.faceSlot, vertex.level);
    eminus_cellOrigin = vertex.cellOrigin;
    eminus_face = vertex.face;
    eminus_emission = float(vertex.emission) / float(MAX_EMISSION);
#ifndef DH_PROGRAM
    eminus_occlusionPoint = vec3(vertex.occlusionPoint, vertex.occlusionInner);
    eminus_occlusionSize = vertex.occlusionSize;
    eminus_occlusion = uvec2(vertex.occlusion, eminus_quad_flags(vertex.mainDiagonal, vertex.overlaps));
#endif

#ifdef DH_PROGRAM
    bool layer = texelFetch(EminusModelRecords, vertex.modelId * MODEL_TEXELS + LAYER_TEXEL).z > 0.0;
    eminus_culled = vertex.culled
            || (layer && texelFetch(EminusAtlas, vertex.atlasCell, EminusAtlasMeanLevel).a < LAYER_KEPT_ALPHA);
    _vert_position = vertex.position;
    _vert_normal = normal;
    _vert_tex_light_coord = lmcoord;
    dhMaterialId = blockId;
#ifdef PACK_SHADOW_PROGRAM
    _vert_color = vec4(1.0);
    eminus_multiTexCoord0 = vec4(vertex.faceUV, 0.0, 1.0);
    eminus_multiTexCoord1 = vec4(vec2(vertex.blockLight, vertex.skyLight) * EMINUS_LIGHT_LEVELS, 0.0, 1.0);
    eminus_packInputs(blockId);
#else
    _vert_color = eminus_faceColor(vertex.atlasCell, vertex.tint);
#endif
#else
    iris_vBlockPos = vertex.voxelPoint;
    iris_TexId = uvec2(0u, uint(min(vertex.face, EMINUS_LAST_AXIS_FACE)));
#endif
}

#ifdef EMINUS_SCREEN_PROBE
const int EMINUS_PROBE_CORNERS = 3;
const int EMINUS_PROBE_FACE = 0;
const float EMINUS_PROBE_DEPTH = 0.5;
const float EMINUS_PROBE_BOTTOM = -1.0;
const float EMINUS_PROBE_TOP = 3.0;

flat out float eminus_probeValue;

void eminus_screenProbe() {
    int texel = gl_VertexIndex / EMINUS_PROBE_CORNERS;
    int corner = gl_VertexIndex % EMINUS_PROBE_CORNERS;
    vec4 point = inverse(EminusProjView) * vec4(eminus_probePoint(texel / EMINUS_PROBE_AXES), EMINUS_PROBE_DEPTH, 1.0);
    EminusVertex hooked = EminusVertex(point.xyz / point.w, EMINUS_NO_BLOCK_ID, EMINUS_PROBE_FACE, false, false,
            vec2(EMINUS_LIGHT_CENTER / EMINUS_LIGHT_LEVELS), EMINUS_ANIMATED_LEVEL, EMINUS_SHADOW_PASS);
    vec4 clipPosition = eminus_vertexPosition(hooked);
    vec2 placed = clipPosition.xy / clipPosition.w;
    eminus_probeValue = eminus_probeEncode(texel % EMINUS_PROBE_AXES == 0 ? placed.x : placed.y);
    float width = 2.0 / float(EMINUS_PROBE_TEXELS);
    float left = width * float(texel) - 1.0;
    gl_Position = vec4(corner == 1 ? left + width : left, corner == 2 ? EMINUS_PROBE_TOP : EMINUS_PROBE_BOTTOM,
            0.0, 1.0);
}
#endif

#if !defined DH_PROGRAM
void main() {
#ifdef EMINUS_SCREEN_PROBE
    eminus_screenProbe();
#else
    eminus_vertex();
#endif
}
#endif

#endif
