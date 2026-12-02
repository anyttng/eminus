#ifndef EMINUS_CORE_FAR_COMPOSITE_VSH_GLSL
#define EMINUS_CORE_FAR_COMPOSITE_VSH_GLSL

void main() {
    vec2 corner = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
    screenUV = corner;
    gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
}

#endif
