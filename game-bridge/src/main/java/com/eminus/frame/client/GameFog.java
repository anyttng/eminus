package com.eminus.frame.client;

import org.joml.Vector4fc;

public record GameFog(float environmentalStart, float environmentalEnd, float renderDistanceStart,
        float renderDistanceEnd, Vector4fc color) {
}
