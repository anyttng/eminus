package com.eminus.client.frame;

import org.joml.Matrix4fc;

public record GameFrame(
        double eyeX,
        double eyeY,
        double eyeZ,
        Matrix4fc cameraRotation,
        float fovDegrees,
        boolean isCameraInAir,
        GameFog fog,
        int renderDistanceChunks,
        long sectionFadeMillis,
        FaceShade shade,
        boolean hasSmoothLighting,
        boolean hasRgss,
        int anisotropy,
        TerrainFilter terrainFilter) {
}
