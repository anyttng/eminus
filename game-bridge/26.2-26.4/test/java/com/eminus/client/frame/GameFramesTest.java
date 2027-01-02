package com.eminus.client.frame;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.handoff.FogOverride;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.OptionsRenderState;

import org.junit.jupiter.api.Test;

class GameFramesTest {
    private static final float ENVIRONMENTAL_START = 10.0F;
    private static final float ENVIRONMENTAL_END = 1024.0F;
    private static final float RENDER_DISTANCE_START = 128.0F;
    private static final float RENDER_DISTANCE_END = 192.0F;
    private static final float SKY_END = 192.0F;
    private static final float CLOUD_END = 176.0F;
    private static final int RENDER_DISTANCE_CHUNKS = 12;
    private static final double FADE_IN_SECONDS = 0.5;

    @Test
    void theRenderDistanceFogGoesToInfinityAndTheFadeInToZero() {
        FogData fog = fogData();
        OptionsRenderState options = options();

        GameFrames.override(fog, options, FogOverride.RENDER_DISTANCE_CLEARED);

        assertEquals(GameFrames.NO_FOG, fog.renderDistanceStart);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceEnd);
        assertEquals(GameFrames.NO_FADE_IN, options.chunkSectionFadeInTime);
    }

    @Test
    void keptAtmosphericFogLeavesTheEnvironmentalFogTheSkyTheCloudsAndTheOtherOptionsAlone() {
        FogData fog = fogData();
        OptionsRenderState options = options();

        GameFrames.override(fog, options, FogOverride.RENDER_DISTANCE_CLEARED);

        assertEquals(ENVIRONMENTAL_START, fog.environmentalStart);
        assertEquals(ENVIRONMENTAL_END, fog.environmentalEnd);
        assertEquals(SKY_END, fog.skyEnd);
        assertEquals(CLOUD_END, fog.cloudEnd);
        assertEquals(RENDER_DISTANCE_CHUNKS, options.renderDistance);
    }

    @Test
    void clearedAtmosphericFogSendsTheEnvironmentalFogToInfinityAndLeavesTheSkyAndCloudsAlone() {
        FogData fog = fogData();
        OptionsRenderState options = options();

        GameFrames.override(fog, options, FogOverride.ALL_CLEARED);

        assertEquals(GameFrames.NO_FOG, fog.environmentalStart);
        assertEquals(GameFrames.NO_FOG, fog.environmentalEnd);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceStart);
        assertEquals(GameFrames.NO_FOG, fog.renderDistanceEnd);
        assertEquals(SKY_END, fog.skyEnd);
        assertEquals(CLOUD_END, fog.cloudEnd);
    }

    @Test
    void keptFogStaysAsTheGameSetItWhileTheFadeInGoesToZero() {
        FogData fog = fogData();
        OptionsRenderState options = options();

        GameFrames.override(fog, options, FogOverride.KEPT);

        assertEquals(ENVIRONMENTAL_START, fog.environmentalStart);
        assertEquals(ENVIRONMENTAL_END, fog.environmentalEnd);
        assertEquals(RENDER_DISTANCE_START, fog.renderDistanceStart);
        assertEquals(RENDER_DISTANCE_END, fog.renderDistanceEnd);
        assertEquals(GameFrames.NO_FADE_IN, options.chunkSectionFadeInTime);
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

    private static OptionsRenderState options() {
        OptionsRenderState options = new OptionsRenderState();
        options.renderDistance = RENDER_DISTANCE_CHUNKS;
        options.chunkSectionFadeInTime = FADE_IN_SECONDS;
        return options;
    }
}
