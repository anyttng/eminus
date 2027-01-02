package com.eminus.frame.client;

import java.util.Objects;

import com.eminus.compat.sodium.SodiumCutout;
import com.eminus.compat.sodium.SodiumMixinPlugin;
import com.eminus.mixin.accessor.LevelRendererAccessor;
import com.eminus.mixin.accessor.ViewAreaAccessor;
import com.eminus.render.far.CompositeFog;
import com.eminus.session.client.ClientSession;
import com.eminus.settings.SettingsService;

import com.mojang.blaze3d.systems.RenderSystem;

import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.joml.Vector4fc;

public final class GameFrames {
    public static final float NO_FOG = Float.MAX_VALUE;

    private static final boolean IS_SHADED = true;
    private static final boolean HAS_RGSS = true;
    private static final int NO_ANISOTROPY = 1;
    private static final float VANILLA_LEAF_CUTOUT = 0.5F;
    private static final float NOT_CAPTURED = Float.NaN;

    private static float fov;
    private static boolean isRenderDistanceFog;
    private static float gameFogStart = NOT_CAPTURED;
    private static float gameFogEnd = NOT_CAPTURED;
    private static boolean isDimensionFog;
    private static boolean isFogSetByMod;
    private static float dimensionFogStart;
    private static float adaptedFogStart;
    private static boolean isFogAdapted;

    public static GameFrame read(Minecraft client) {
        Camera camera = client.gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition();
        ClientLevel level = Objects.requireNonNull(client.level, "a frame is read with a level");

        return new GameFrame(eye.x, eye.y, eye.z,
                new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf())), fov,
                camera.getFluidInCamera() == FogType.NONE, fog(), client.options.getEffectiveRenderDistance(),
                new FaceShade(level.getShade(Direction.DOWN, IS_SHADED), level.getShade(Direction.UP, IS_SHADED),
                        level.getShade(Direction.NORTH, IS_SHADED), level.getShade(Direction.SOUTH, IS_SHADED),
                        level.getShade(Direction.WEST, IS_SHADED), level.getShade(Direction.EAST, IS_SHADED)),
                client.options.ambientOcclusion().get(), !HAS_RGSS, NO_ANISOTROPY, TerrainFilter.NEAREST);
    }

    public static float leafCutout() {
        return SodiumMixinPlugin.isSodiumPresent() ? SodiumCutout.read(VANILLA_LEAF_CUTOUT) : VANILLA_LEAF_CUTOUT;
    }

    public static void captureFov(double levelFov) {
        fov = (float) levelFov;
    }

    public static void clearFogBranch() {
        isRenderDistanceFog = false;
        isDimensionFog = false;
        isFogAdapted = false;
        gameFogStart = NOT_CAPTURED;
        gameFogEnd = NOT_CAPTURED;
    }

    public static void markRenderDistanceFog() {
        isRenderDistanceFog = true;
    }

    public static void captureGameFog() {
        gameFogStart = RenderSystem.getShaderFogStart();
        gameFogEnd = RenderSystem.getShaderFogEnd();
    }

    public static void settleFogBranch(Camera camera) {
        boolean isGamePair = isGamePair(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), gameFogStart,
                gameFogEnd);
        isFogSetByMod = !isGamePair && !isBossFog()
                && isAtmosphericFog(gameFogEnd, isRenderDistanceFog || isDimensionFog, isInOpenAir(camera));
        isRenderDistanceFog = isRenderDistanceFog && isGamePair;
    }

    public static void stretchModFog(double eyeY) {
        if (!isFogSetByMod) {
            return;
        }

        float end = RenderSystem.getShaderFogEnd();
        float weight = ClientSession.fogAdaptWeight(end, eyeY);
        if (weight > 0.0F) {
            RenderSystem.setShaderFogEnd(CompositeFog.adaptedEnd(end, weight,
                    SettingsService.get().getSettings().farRenderCells()));
        }
    }

    static boolean isGamePair(float start, float end, float gameStart, float gameEnd) {
        return start == gameStart && end == gameEnd;
    }

    static boolean isAtmosphericFog(float gameEnd, boolean isGameBranchAtmospheric, boolean isInOpenAir) {
        boolean isSetupReplacedByMod = Float.isNaN(gameEnd);
        return isSetupReplacedByMod ? isInOpenAir : isGameBranchAtmospheric;
    }

    private static boolean isInOpenAir(Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE && !(camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
    }

    public static boolean isBossFog() {
        return Minecraft.getInstance().gui.getBossOverlay().shouldCreateWorldFog();
    }

    public static void captureDimensionFogStart(float start) {
        dimensionFogStart = start;
        isDimensionFog = true;
    }

    public static float adaptFog(float environmentalEnd, float weight) {
        int farCells = SettingsService.get().getSettings().farRenderCells();
        adaptedFogStart = CompositeFog.adaptedStart(dimensionFogStart, weight, farCells);
        isFogAdapted = true;
        return CompositeFog.adaptedEnd(environmentalEnd, weight, farCells);
    }

    public static float adaptFogStart(float start) {
        return isFogAdapted ? adaptedFogStart : start;
    }

    public static GameFog fog() {
        return fog(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), isRenderDistanceFog,
                new Vector4f(RenderSystem.getShaderFogColor()));
    }

    public static boolean isSectionCompiled(LevelRenderer renderer, BlockPos pos) {
        return renderer.isSectionCompiled(pos);
    }

    // isSectionCompiled answers for whatever section fills the ring slot.
    @SuppressWarnings("ReferenceEquality")
    public static boolean isGridSectionDrawable(LevelRenderer renderer, BlockPos pos) {
        ViewArea viewArea = ((LevelRendererAccessor) renderer).eminus$viewArea();
        SectionRenderDispatcher.RenderSection section =
                viewArea == null ? null : ((ViewAreaAccessor) viewArea).eminus$renderSectionAt(pos);
        return section != null && section.getOrigin().equals(pos)
                && section.getCompiled() != SectionRenderDispatcher.CompiledSection.UNCOMPILED;
    }

    public static void visibleSections(LevelRenderer renderer, LongSet into) {
        into.clear();
        for (SectionRenderDispatcher.RenderSection section : ((LevelRendererAccessor) renderer).eminus$visibleSections()) {
            into.add(SectionPos.asLong(section.getOrigin()));
        }
    }

    public static void overrideNearField(boolean shouldClearAtmosphericFog) {
        if (shouldClear(isRenderDistanceFog, shouldClearAtmosphericFog)) {
            RenderSystem.setShaderFogStart(NO_FOG);
            RenderSystem.setShaderFogEnd(NO_FOG);
        }
    }

    static GameFog fog(float start, float end, boolean isRenderDistanceFog, Vector4fc color) {
        return isRenderDistanceFog
                ? new GameFog(NO_FOG, NO_FOG, start, end, color)
                : new GameFog(start, end, NO_FOG, NO_FOG, color);
    }

    static boolean shouldClear(boolean isRenderDistanceFog, boolean shouldClearAtmosphericFog) {
        return isRenderDistanceFog || shouldClearAtmosphericFog;
    }

    private GameFrames() {
    }
}
