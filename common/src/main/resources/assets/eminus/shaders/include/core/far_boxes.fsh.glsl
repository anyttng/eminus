#ifndef EMINUS_CORE_FAR_BOXES_FSH_GLSL
#define EMINUS_CORE_FAR_BOXES_FSH_GLSL

float box_fog(float distance) {
    if (distance <= BoxFogStart) {
        return 0.0;
    }
    if (distance >= BoxFogEnd) {
        return 1.0;
    }

    return (distance - BoxFogStart) / (BoxFogEnd - BoxFogStart);
}

void main() {
    vec4 color = vertexColor;
    if (color.a == 0.0) {
        discard;
    }

#ifdef NEAR_RANGE
    if (-(BoxView * vec4(eyePoint, 1.0)).z >= BoxNearPlane) {
        discard;
    }

    color.rgb = mix(color.rgb, BoxFogColor.rgb, box_fog(length(eyePoint)) * BoxFogColor.a);
#endif

    fragColor = color;
}

#endif
