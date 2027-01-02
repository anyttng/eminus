package com.eminus.frame.client;

import com.eminus.render.far.CompositeFog;
import com.eminus.session.client.ClientSession;
import com.eminus.settings.SettingsService;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.FogData;

public final class AtmosphericFog {
    private static final float NOT_CAPTURED = Float.NaN;

    private static float attributeEnd = NOT_CAPTURED;
    private static float gameStart = NOT_CAPTURED;
    private static float gameEnd = NOT_CAPTURED;

    public static void forget() {
        attributeEnd = NOT_CAPTURED;
        gameStart = NOT_CAPTURED;
        gameEnd = NOT_CAPTURED;
    }

    public static void captureAttributeEnd(float end) {
        attributeEnd = end;
    }

    public static void captureGamePair(FogData fog) {
        gameStart = fog.environmentalStart;
        gameEnd = fog.environmentalEnd;
    }

    public static void adapt(FogData fog, Camera camera) {
        if (GameFrames.isBossFog()) {
            return;
        }

        boolean isGamePair = fog.environmentalStart == gameStart && fog.environmentalEnd == gameEnd;
        float weight = ClientSession.fogAdaptWeight(isGamePair ? attributeEnd : fog.environmentalEnd,
                camera.position().y);
        if (weight == 0.0F) {
            return;
        }

        int farCells = SettingsService.get().getSettings().farRenderCells();
        if (!GameOwnFog.isReplacedByMod(camera.attributeProbe())) {
            fog.environmentalStart = CompositeFog.adaptedStart(fog.environmentalStart, gameStart, weight, farCells);
        }

        fog.environmentalEnd = CompositeFog.adaptedEnd(fog.environmentalEnd, weight, farCells);
    }

    private AtmosphericFog() {
    }
}
