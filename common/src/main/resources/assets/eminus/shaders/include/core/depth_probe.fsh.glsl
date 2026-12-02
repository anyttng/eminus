#ifndef EMINUS_CORE_DEPTH_PROBE_FSH_GLSL
#define EMINUS_CORE_DEPTH_PROBE_FSH_GLSL

void main() {
    fragColor = vec4(1, 1, 1, 1);
    gl_FragDepth = ProbeDepth;
}

#endif
