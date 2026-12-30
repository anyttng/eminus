package com.eminus.client.frame;

import java.util.Objects;

import com.eminus.compat.sodium.SodiumTerrainFilter;
import com.eminus.handoff.FogOverride;
import com.eminus.render.far.CompositeFog;
import com.eminus.settings.SettingsService;

import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class GameFrames {
    public static final float NO_FOG = Float.MAX_VALUE;
    public static final double NO_FADE_IN = 0.0;

    private static final double MILLIS_PER_SECOND = 1000.0;
    private static final int NO_ANISOTROPY = 1;

    public static GameFrame read(Minecraft client) {
        GameRenderState state = client.gameRenderer.gameRenderState();
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        CardinalLighting shade = Objects.requireNonNull(client.level, "a frame is read with a level")
                .cardinalLighting();

        return new GameFrame(eye.x, eye.y, eye.z, camera.getViewRotationMatrix(new Matrix4f()), camera.getFov(),
                camera.getFluidInCamera() == FogType.NONE, fog(state), state.optionsRenderState.renderDistance,
                Mth.floor(state.optionsRenderState.chunkSectionFadeInTime * MILLIS_PER_SECOND),
                new FaceShade(shade.down(), shade.up(), shade.north(), shade.south(), shade.west(), shade.east()),
                state.optionsRenderState.ambientOcclusion,
                state.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS,
                state.optionsRenderState.textureFiltering == TextureFilteringMethod.ANISOTROPIC
                        ? state.optionsRenderState.maxAnisotropyValue : NO_ANISOTROPY,
                SodiumTerrainFilter.read());
    }

    public static GameFog fog() {
        return fog(Minecraft.getInstance().gameRenderer.gameRenderState());
    }

    public static double sectionFadeInSeconds() {
        return Minecraft.getInstance().gameRenderer.gameRenderState().optionsRenderState.chunkSectionFadeInTime;
    }

    public static boolean isSectionDrawn(LevelRenderer renderer, BlockPos pos, long fadeMillis) {
        return renderer.isSectionCompiledAndVisible(pos);
    }

    @SuppressWarnings("ReferenceEquality")
    public static void drawnSections(LevelRenderer renderer, LongSet into) {
        into.clear();
        for (SectionRenderDispatcher.RenderSection section : renderer.visibleSections()) {
            if (section.getSectionMesh() != CompiledSectionMesh.UNCOMPILED) {
                into.add(section.getSectionNode());
            }
        }
    }

    @SuppressWarnings("ReferenceEquality")
    public static boolean isSectionEmpty(LevelRenderer renderer, BlockPos pos) {
        ViewArea viewArea = renderer.viewArea();
        SectionRenderDispatcher.RenderSection section = viewArea == null ? null : viewArea.getRenderSectionAt(pos);
        return section != null && section.getSectionNode() == SectionPos.asLong(pos)
                && section.getSectionMesh() == CompiledSectionMesh.EMPTY;
    }

    public static void overrideNearField(Minecraft client, FogOverride fogOverride) {
        GameRenderState state = client.gameRenderer.gameRenderState();
        override(state.levelRenderState.cameraRenderState.fogData, state.optionsRenderState, fogOverride);
    }

    static void override(FogData fog, OptionsRenderState options, FogOverride fogOverride) {
        if (fogOverride != FogOverride.KEPT) {
            fog.renderDistanceStart = NO_FOG;
            fog.renderDistanceEnd = NO_FOG;
        }
        if (fogOverride == FogOverride.ALL_CLEARED) {
            fog.environmentalStart = NO_FOG;
            fog.environmentalEnd = NO_FOG;
        }

        options.chunkSectionFadeInTime = NO_FADE_IN;
    }

    public static boolean isBossFog() {
        return Minecraft.getInstance().gui.hud.getBossOverlay().shouldCreateWorldFog();
    }

    public static float adaptFog(FogData fog, float environmentalEnd, float weight) {
        int farCells = SettingsService.get().getSettings().farRenderCells();
        fog.environmentalStart = CompositeFog.adaptedStart(fog.environmentalStart, weight, farCells);
        return CompositeFog.adaptedEnd(environmentalEnd, weight, farCells);
    }

    private static GameFog fog(GameRenderState state) {
        FogData fog = state.levelRenderState.cameraRenderState.fogData;
        return new GameFog(fog.environmentalStart, fog.environmentalEnd, fog.renderDistanceStart,
                fog.renderDistanceEnd, new Vector4f(fog.color));
    }

    private GameFrames() {
    }
}
