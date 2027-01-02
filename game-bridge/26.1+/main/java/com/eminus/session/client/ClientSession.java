package com.eminus.session.client;

import java.nio.file.Path;
import java.util.BitSet;
import java.util.Collection;
import java.util.Objects;

import com.eminus.Eminus;
import com.eminus.beam.BeamSet;
import com.eminus.beam.client.BeamTriggers;
import com.eminus.box.BoxRegistry;
import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.compat.iris.program.PackSlot;
import com.eminus.frame.client.GameFrame;
import com.eminus.frame.client.GameFrames;
import com.eminus.frame.client.GameOwnFog;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.client.Gpus;
import com.eminus.handoff.FogOverride;
import com.eminus.handoff.NearFieldOverride;
import com.eminus.ingest.IngestService;
import com.eminus.ingest.IngestTrigger;
import com.eminus.model.PackBlocks;
import com.eminus.model.client.ClientBakery;
import com.eminus.render.far.client.ArenaCeilingWatch;
import com.eminus.render.far.client.FarRenderer;
import com.eminus.render.far.client.FarStart;
import com.eminus.render.far.client.pass.AlphaCuts;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.session.StoreFolders;
import com.eminus.session.WorldIdentity;
import com.eminus.settings.Settings;
import com.eminus.settings.SettingsService;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class ClientSession {
    public static final Identifier RELOAD_ID = Identifier.fromNamespaceAndPath(Eminus.MODID, "far_renderer");
    public static final int CLIENT_EXTRA_CHUNKS = 3;

    private static final String IN_SESSION = "reached only inside a session";
    private static final String WITH_LEVEL = "a renderer starts only with a runtime and a level";
    private static final String TESTED = "hasSingleplayerServer tests it";

    private static boolean areHeldChunksPending;
    private static boolean isOverShaderPack;
    private static boolean isInShaderPack;
    private static boolean isThroughDhPrograms;
    private static int renderedBiomeBlend;
    private static PackBlocks renderedPackBlocks = PackBlocks.NONE;
    private static @Nullable EminusInstance instance;
    private static @Nullable DimensionRuntime runtime;
    private static @Nullable FarRenderer renderer;
    private static @Nullable String refusal;
    private static @Nullable ArenaCeilingWatch refusedCeilingWatch;
    private static @Nullable Settings rendered;
    private static @Nullable ClientLevel level;
    private static String world = "";

    public static void login() {
        if (instance != null) {
            return;
        }

        IrisShaderPack.listenToShadowPass();
        Minecraft minecraft = Minecraft.getInstance();
        world = worldName(minecraft);
        Settings settings = SettingsService.get().getSettings();
        instance = EminusInstance.start(
                storeBase(minecraft),
                settings.workerThreadCount(),
                settings.lodQuality().storedLevel(),
                System::currentTimeMillis);
    }

    public static void disconnect() {
        BoxRegistry.get().clear();
        StoreUpgradeNotice.forget();
        endSession();
    }

    private static void endSession() {
        if (instance == null) {
            return;
        }

        stopRenderer();
        SaveImports.stop();
        level = null;
        GameOwnFog.forget();
        runtime = null;
        instance.shutdown();
        instance = null;
    }

    public static void resourcesReloaded() {
        if (runtime != null) {
            restartRenderer();
        }
    }

    public static void settingsChanged(Settings updated) {
        IrisShaderPack.settingsChanged(updated);
        if (instance == null) {
            return;
        }

        if (!updated.isIngestionOn() && level != null) {
            areHeldChunksPending = true;
        }

        if (updated.lodQuality().storedLevel() != instance.getLowestStoredLevel()) {
            restartSession();
            return;
        }

        if (updated.workerThreadCount() != instance.getWorkerThreadCount()) {
            instance.resizeWorkers(updated.workerThreadCount());
        }

        if (runtime == null || rendered == null) {
            return;
        }

        boolean shouldResize = FarRenderer.shouldResize(rendered, updated);
        if (FarRenderer.shouldRecreate(rendered, updated) || (shouldResize && renderer == null)) {
            restartRenderer();
        } else if (renderer != null) {
            if (shouldResize) {
                renderer.resize(Minecraft.getInstance(), updated);
            }
            renderer.retexture(updated.lodQuality());
            rendered = updated;
        }
    }

    public static void captureLevelProjection(Matrix4fc levelProjection, Matrix4fc cameraProjection) {
        if (renderer != null) {
            renderer.captureLevelProjection(levelProjection, cameraProjection);
        }
    }

    public static void captureLevelView(Matrix4fc levelView) {
        if (renderer != null) {
            renderer.captureLevelView(levelView);
        }
    }

    public static void drawFarLayer() {
        FarRenderer drawn = ownTargetRenderer();
        if (drawn != null) {
            drawn.frame(Minecraft.getInstance());
        }
    }

    public static void drawFarLayerOverShaderPack() {
        if (renderer != null && isOverShaderPack && !isInShaderPack) {
            renderer.frame(Minecraft.getInstance());
        }
    }

    public static void drawFarLayerInShaderPack(Object pipeline, PackSlot slot) {
        if (renderer != null && isInShaderPack) {
            IrisShaderPack.drawInPack(renderer, pipeline, slot);
        }
    }

    public static void drawFarLayerInShadowPass(Matrix4fc shadowView, Matrix4fc shadowProjection) {
        if (renderer != null && isInShaderPack) {
            IrisShaderPack.drawShadow(renderer, shadowView, shadowProjection);
        }
    }

    public static void drawTranslucentFarLayerInShadowPass() {
        if (renderer != null && isInShaderPack) {
            IrisShaderPack.drawShadowTranslucent(renderer);
        }
    }

    public static void drawLodShadowMapInShadowPass() {
        if (renderer != null && isInShaderPack) {
            IrisShaderPack.drawLodShadowMap(renderer);
        }
    }

    // mc/26.3: LevelRendererMixin asks it before deferring the game's translucent terrain.
    public static boolean isDrawingInOwnTarget() {
        return ownTargetRenderer() != null;
    }

    private static @Nullable FarRenderer ownTargetRenderer() {
        return isOverShaderPack ? null : renderer;
    }

    public static void overrideNearField() {
        Minecraft client = Minecraft.getInstance();
        if (renderer != null) {
            renderer.newFrame();
        }
        readShaderPack();
        if (renderer == null || client.level == null) {
            NearFieldOverride.skip();
            return;
        }

        GameFrame game = GameFrames.read(client);
        if (renderer.isCovering(game.fog(), game.renderDistanceChunks())) {
            GameFrames.overrideNearField(client, fogOverride(game));
            NearFieldOverride.apply();
        } else {
            NearFieldOverride.skip();
        }
    }

    private static FogOverride fogOverride(GameFrame game) {
        if (isOverShaderPack) {
            return FogOverride.KEPT;
        }

        return game.isCameraInAir() && !SettingsService.get().getSettings().hasFog() ? FogOverride.ALL_CLEARED
                : FogOverride.RENDER_DISTANCE_CLEARED;
    }

    public static float fogAdaptWeight(float environmentalEnd, double eyeY) {
        Minecraft client = Minecraft.getInstance();
        return renderer == null || client.level == null || isOverShaderPack ? 0.0F : renderer.fogAdaptWeight(
                environmentalEnd, client.options.getEffectiveRenderDistance(), eyeY, client.level);
    }

    private static void readShaderPack() {
        boolean isIrisInUse = IrisShaderPack.isInUse();
        boolean isInUse = isIrisInUse || OtherShaderPacks.isInUse();
        boolean isInside = isIrisInUse && renderer != null && IrisShaderPack.tryPreparePackPath(renderer);
        boolean isDrawingThroughDhPrograms = isInside && IrisShaderPack.isDrawingThroughDhPrograms();
        if (renderer != null) {
            renderer.cutWith(isIrisInUse && !isInside ? IrisShaderPack.overFrameCuts() : AlphaCuts.OWN);
        }
        if (isInUse != isOverShaderPack || isInside != isInShaderPack || isDrawingThroughDhPrograms != isThroughDhPrograms) {
            isOverShaderPack = isInUse;
            isInShaderPack = isInside;
            isThroughDhPrograms = isDrawingThroughDhPrograms;
            Eminus.LOGGER.info(isDrawingThroughDhPrograms
                    ? "Shader pack has no Eminus contract: the far layer draws through its Distant Horizons programs"
                    : isInside ? "Shader pack carries the Eminus contract: the far layer draws inside the pack"
                    : isInUse ? "Shader pack in use: the far layer draws over the pack's finished frame"
                    : "No shader pack: the far layer draws in its own target");
        }
    }

    public static @Nullable EminusInstance getInstance() {
        return instance;
    }

    public static @Nullable DimensionRuntime getRuntime() {
        return runtime;
    }

    public static @Nullable FarRenderer getRenderer() {
        return renderer;
    }

    public static PackBlocks getPackBlocks() {
        return renderedPackBlocks;
    }

    public static @Nullable String getRefusal() {
        return refusal;
    }

    @SuppressWarnings("ReferenceEquality")
    public static void tick() {
        if (instance == null) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel current = minecraft.level;
        if (current != level) {
            swapLevel(current);
        }

        restartOnStaleInputs(minecraft);
        growOnReturnedMemory(minecraft);
        StoreUpgradeNotice.post(minecraft);
        SaveImports.tick(minecraft, instance, runtime, level);
        if (areHeldChunksPending) {
            submitHeldChunks();
        }

        ClientLevel ticking = level;
        if (ticking == null) {
            return;
        }

        IngestService ingest = ingestFor(ticking);
        if (ingest != null) {
            ingest.pollDebounce(ticking, System.currentTimeMillis());
        }
    }

    @SuppressWarnings("ReferenceEquality")
    private static void restartOnStaleInputs(Minecraft minecraft) {
        if (renderer != null && minecraft.options.biomeBlendRadius().get() != renderedBiomeBlend) {
            restartRenderer();
        }

        PackBlocks packBlocks = IrisShaderPack.nextPackBlocks(renderedPackBlocks);
        if (renderer != null && packBlocks != renderedPackBlocks) {
            Eminus.LOGGER.info("Shader pack blocks changed, moved blocks {}: the far layer rebuilds",
                    packBlocks.moved());
            restartRenderer();
        }
    }

    private static void growOnReturnedMemory(Minecraft minecraft) {
        FarRenderer running = renderer;
        ArenaCeilingWatch watch = running != null ? running.getCeilingWatch() : refusedCeilingWatch;
        long heldBytes = running != null ? running.getArenaBytes() : 0L;
        if (watch == null || !watch.hasMemoryReturned(System.nanoTime(), heldBytes, Gpus::readFreeBytes)) {
            return;
        }

        Settings built = rendered;
        if (running != null && built != null && !watch.isArenaSparse()) {
            running.resize(minecraft, built);
        } else {
            restartRenderer();
        }
    }

    public static void submitChunk(LevelChunk chunk, IngestTrigger trigger) {
        IngestService ingest = ingestFor(chunk.getLevel());
        if (ingest != null) {
            ingest.submitChunk(chunk, trigger);
        }

        BeamSet beams = beamsFor(chunk.getLevel());
        if (beams != null && (trigger == IngestTrigger.PACKET || trigger == IngestTrigger.HELD)) {
            BeamTriggers.chunkArrived(beams, chunk);
        }
    }

    public static void biomesReplaced(ClientLevel source, Collection<ChunkPos> changed) {
        IngestService ingest = ingestFor(source);
        if (ingest != null) {
            ingest.submitBiomeChange(source, changed);
        }
    }

    public static void blockChanged(ClientLevel source, BlockPos pos) {
        IngestService ingest = ingestFor(source);
        if (ingest != null) {
            ingest.markBlockChange(pos, System.currentTimeMillis());
        }

        BeamSet beams = beamsFor(source);
        if (beams != null) {
            BeamTriggers.blockChanged(beams, source, pos);
        }
    }

    public static void beaconTicked(Level source, BlockPos pos, BeaconBlockEntity beacon) {
        BeamSet beams = beamsFor(source);
        if (beams != null) {
            BeamTriggers.ticked(beams, source, pos, beacon);
        }
    }

    public static void lightUpdated(ClientLevel source, SectionPos pos) {
        IngestService ingest = ingestFor(source);
        if (ingest != null) {
            ingest.markLightUpdate(pos, System.currentTimeMillis());
        }
    }

    public static void lightPacketApplied(ClientLevel source, int chunkX, int chunkZ, BitSet sections) {
        IngestService ingest = ingestFor(source);
        if (ingest != null) {
            ingest.markLightPacket(chunkX, chunkZ, sections, source.getLightEngine().getMinLightSection(),
                    System.currentTimeMillis());
        }
    }

    @SuppressWarnings("ReferenceEquality")
    private static @Nullable IngestService ingestFor(Level source) {
        if (runtime == null || source != level) {
            return null;
        }

        return SettingsService.get().getSettings().isIngestionOn() ? runtime.getIngest() : null;
    }

    @SuppressWarnings("ReferenceEquality")
    private static @Nullable BeamSet beamsFor(Level source) {
        if (runtime == null || source != level) {
            return null;
        }

        return SettingsService.get().getSettings().isIngestionOn() ? runtime.getBeams() : null;
    }

    private static void swapLevel(@Nullable ClientLevel current) {
        level = current;
        if (current == null) {
            stopRenderer();
            releaseRuntime();
            areHeldChunksPending = false;
            return;
        }

        Gpu next = Gpus.create();
        long replacedArenaBytes = replacedArenaBytes();
        stopRenderer();
        releaseRuntime();
        runtime = Objects.requireNonNull(instance, IN_SESSION).acquire(identityOf(current), current.getMinY());
        StoreUpgradeNotice.opened(runtime);
        startRenderer(next, replacedArenaBytes);
        areHeldChunksPending = true;
    }

    private static void releaseRuntime() {
        if (runtime != null) {
            Objects.requireNonNull(instance, IN_SESSION).release(runtime);
            runtime = null;
        }
    }

    private static void submitHeldChunks() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel shown = level;
        if (shown == null) {
            return;
        }

        IngestService ingest = ingestFor(shown);
        if (ingest == null || minecraft.player == null) {
            return;
        }

        areHeldChunksPending = false;
        ChunkPos center = minecraft.player.chunkPosition();
        int radiusChunks = minecraft.options.getEffectiveRenderDistance() + CLIENT_EXTRA_CHUNKS;

        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                int chunkX = center.x() + dx;
                int chunkZ = center.z() + dz;
                LevelChunk chunk = shown.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk != null) {
                    ingest.submitChunk(chunk, IngestTrigger.HELD);
                }
            }
        }
    }

    private static void restartSession() {
        endSession();
        login();
    }

    private static void restartRenderer() {
        Gpu next = Gpus.create();
        long replacedArenaBytes = replacedArenaBytes();
        stopRenderer();
        startRenderer(next, replacedArenaBytes);
    }

    private static long replacedArenaBytes() {
        return renderer == null ? 0L : renderer.getArenaBytes();
    }

    private static void startRenderer(Gpu gpu, long replacedArenaBytes) {
        Minecraft minecraft = Minecraft.getInstance();
        Settings settings = captureRenderedInputs(minecraft);
        FarStart start = FarStart.start(minecraft, gpu, Objects.requireNonNull(instance, IN_SESSION),
                Objects.requireNonNull(runtime, WITH_LEVEL), Objects.requireNonNull(level, WITH_LEVEL).getHeight(),
                settings, replacedArenaBytes, renderedPackBlocks);
        renderer = start.renderer();
        refusal = start.refusal();
        refusedCeilingWatch = start.ceilingWatch();
    }

    private static Settings captureRenderedInputs(Minecraft minecraft) {
        Settings settings = SettingsService.get().getSettings();
        rendered = settings;
        renderedBiomeBlend = minecraft.options.biomeBlendRadius().get();
        renderedPackBlocks = IrisShaderPack.nextPackBlocks(renderedPackBlocks);
        return settings;
    }

    private static void stopRenderer() {
        refusal = null;
        refusedCeilingWatch = null;
        if (renderer != null) {
            IrisShaderPack.rendererStopped();
            renderer.close();
            renderer = null;
        }
    }

    private static WorldIdentity identityOf(ClientLevel current) {
        return new WorldIdentity(world, GameSeed.of(current), current.dimension().identifier().toString());
    }

    private static Path storeBase(Minecraft minecraft) {
        if (minecraft.hasSingleplayerServer()) {
            return StoreFolders.singleplayerBase(Objects.requireNonNull(minecraft.getSingleplayerServer(), TESTED)
                    .getWorldPath(LevelResource.ROOT));
        }

        return StoreFolders.multiplayerBase(minecraft.gameDirectory.toPath(), serverAddress(minecraft));
    }

    private static String worldName(Minecraft minecraft) {
        if (minecraft.hasSingleplayerServer()) {
            return Objects.requireNonNull(minecraft.getSingleplayerServer(), TESTED).getWorldData().getLevelName();
        }

        return serverAddress(minecraft);
    }

    private static String serverAddress(Minecraft minecraft) {
        ServerData server = minecraft.getCurrentServer();
        return server == null ? "" : server.ip;
    }

    private ClientSession() {
    }
}
