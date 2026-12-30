package com.eminus.client.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.handoff.FogOverride;
import com.eminus.handoff.NearFieldOverride;

import net.minecraft.client.renderer.fog.FogData;

import org.junit.jupiter.api.Test;

class GameFramesTest {
    private static final float ENVIRONMENTAL_START = 10.0F;
    private static final float ENVIRONMENTAL_END = 1024.0F;
    private static final float RENDER_DISTANCE_START = 128.0F;
    private static final float RENDER_DISTANCE_END = 192.0F;
    private static final float SKY_END = 192.0F;
    private static final float CLOUD_END = 176.0F;
    private static final double FADE_IN_SECONDS = 0.5;

    @Test
    void theRenderDistanceFogGoesToInfinityAndTheFadeInToZero() {
        FogData fog = fogData();

        GameFrames.override(fog, FogOverride.RENDER_DISTANCE_CLEARED);
        NearFieldOverride.apply();

        assertEquals(GameFrames.NO_FOG, fog.renderDistanceStart);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceEnd);
        assertEquals(GameFrames.NO_FADE_IN, GameFrames.sectionFadeInSeconds(FADE_IN_SECONDS));
    }

    @Test
    void aSkippedOverrideLeavesTheFadeInAtTheOption() {
        NearFieldOverride.apply();

        NearFieldOverride.skip();

        assertEquals(FADE_IN_SECONDS, GameFrames.sectionFadeInSeconds(FADE_IN_SECONDS));
    }

    @Test
    void keptAtmosphericFogLeavesTheEnvironmentalFogTheSkyAndTheCloudsAlone() {
        FogData fog = fogData();

        GameFrames.override(fog, FogOverride.RENDER_DISTANCE_CLEARED);

        assertEquals(ENVIRONMENTAL_START, fog.environmentalStart);
        assertEquals(ENVIRONMENTAL_END, fog.environmentalEnd);
        assertEquals(SKY_END, fog.skyEnd);
        assertEquals(CLOUD_END, fog.cloudEnd);
    }

    @Test
    void clearedAtmosphericFogSendsTheEnvironmentalFogToInfinityAndLeavesTheSkyAndCloudsAlone() {
        FogData fog = fogData();

        GameFrames.override(fog, FogOverride.ALL_CLEARED);

        assertEquals(GameFrames.NO_FOG, fog.environmentalStart);
        assertEquals(GameFrames.NO_FOG, fog.environmentalEnd);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceStart);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceEnd);
        assertEquals(SKY_END, fog.skyEnd);
        assertEquals(CLOUD_END, fog.cloudEnd);
    }

    @Test
    void keptFogStaysAsTheGameSetIt() {
        FogData fog = fogData();

        GameFrames.override(fog, FogOverride.KEPT);

        assertEquals(ENVIRONMENTAL_START, fog.environmentalStart);
        assertEquals(ENVIRONMENTAL_END, fog.environmentalEnd);
        assertEquals(RENDER_DISTANCE_START, fog.renderDistanceStart);
        assertEquals(RENDER_DISTANCE_END, fog.renderDistanceEnd);
    }

    private static FogData fogData() {
        FogData fog = new FogData();
        fog.environmentalStart = ENVIRONMENTAL_START;
        fog.environmentalEnd = ENVIRONMENTAL_END;
        fog.renderDistanceStart = RENDER_DISTANCE_START;
        fog.renderDistanceEnd = RENDER_DISTANCE_END;
        fog.skyEnd = SKY_END;
        fog.cloudEnd = CLOUD_END;
        return fog;
    }
}
