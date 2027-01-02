package com.eminus.render.far.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import com.eminus.Eminus;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.FarDistance;
import com.eminus.frame.client.GameFog;
import com.eminus.frame.client.GameFrame;
import com.eminus.frame.client.GameFrames;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Sampler;
import com.eminus.gpu.texture.Texture;
import com.eminus.handoff.NearBox;
import com.eminus.handoff.NearPlane;
import com.eminus.handoff.NearReach;
import com.eminus.handoff.NearSections;
import com.eminus.handoff.client.NearFields;
import com.eminus.handoff.client.NearMaskPass;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.ingest.IngestService;
import com.eminus.mesh.MeshService;
import com.eminus.mesh.client.MeshWiring;
import com.eminus.mesh.output.CellMesh;
import com.eminus.model.client.ClientBakery;
import com.eminus.model.client.ModelPublisher;
import com.eminus.render.arena.ArenaSizing;
import com.eminus.render.arena.MeshSlot;
import com.eminus.render.arena.client.ArenaState;
import com.eminus.render.arena.client.GeometryArena;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.CameraOrigin;
import com.eminus.render.far.CompositeFog;
import com.eminus.render.far.DrawCommands;
import com.eminus.render.far.MeshOrder;
import com.eminus.render.far.TurnMargin;
import com.eminus.render.far.client.pass.AlphaCuts;
import com.eminus.render.far.client.pass.CompositePass;
import com.eminus.render.far.client.pass.FarFrame;
import com.eminus.render.far.client.pass.FarProjection;
import com.eminus.render.far.client.pass.FarQuads;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.render.far.client.pass.IndirectCommands;
import com.eminus.render.far.client.pass.MergedDepthPass;
import com.eminus.render.far.client.pass.OcclusionReads;
import com.eminus.render.far.client.pass.OpaquePass;
import com.eminus.render.far.client.pass.TranslucentPass;
import com.eminus.render.far.client.shadow.FarShadow;
import com.eminus.render.far.client.shadow.LodShadowMap;
import com.eminus.render.far.shadow.WideShadowReach;
import com.eminus.render.tree.TreeManager;
import com.eminus.render.tree.node.NodeRow;
import com.eminus.render.tree.node.TreeExtent;
import com.eminus.render.tree.output.RenderList;
import com.eminus.render.tree.output.TreeBatch;
import com.eminus.render.tree.view.CameraFrame;
import com.eminus.session.DimensionRuntime;
import com.eminus.session.EminusInstance;
import com.eminus.session.client.ClientSession;
import com.eminus.settings.Settings;
import com.eminus.settings.SettingsService;
import com.eminus.settings.lod.GrassAndFlowers;
import com.eminus.settings.lod.LodQuality;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public final class FarRenderer implements AutoCloseable {
    public static final String ARENA_CAP_PROPERTY = "eminus.arena.maxMiB";
    public static final String ARENA_FLOOR_PROPERTY = "eminus.arena.minMiB";
    public static final String ATLAS_FIRST_MIP_PROPERTY = "eminus.atlas.firstMip";
    private static final int NO_MODELS_SENT = -1;

    private final Gpu gpu;
    private final DepthConvention depth;
    private final int levelHeightBlocks;
    private final DimensionRuntime runtime;
    private final ClientBakery baking;
    private final ModelPublisher models;
    private final GeometryArena arena;
    private final FarTarget target;
    private final FarFrame frame;
    private final NearMaskPass mask;
    private final NearSectionTable nearSections;
    private final NearSectionTable shadowNearSections;
    private final OpaquePass opaque;
    private final OcclusionReads occlusion;
    private final TranslucentPass translucent;
    private final CompositePass composite;
    private final FarOverlays overlays;
    private final DrawCommands commands = new DrawCommands(IndirectCommands.START_COMMANDS);
    private final MeshOrder order = new MeshOrder();
    private final FarProjection projection = new FarProjection();
    private final LevelMatrices levelMatrices = new LevelMatrices();
    private final Matrix4f farProjection = new Matrix4f();
    private final Matrix4f farViewProjection = new Matrix4f();
    private final Matrix4f gameViewProjection = new Matrix4f();
    private final FrustumIntersection drawFrustum = new FrustumIntersection();
    private final TurnMargin turnMargin = new TurnMargin();
    private final TreeManager tree;
    private final FarDraw draw;
    private final FarShadow shadow;
    private final LodShadowMap lodShadow;

    private IndirectCommands indirect;
    private @Nullable ArenaCeilingWatch ceilingWatch;
    @SuppressWarnings("NullAway.Init")
    private CompositeFog fog;
    @SuppressWarnings("NullAway.Init")
    private Vector4fc fogColor;
    @SuppressWarnings("NullAway.Init")
    private volatile MeshService meshes;
    private RenderList renderList = RenderList.EMPTY;
    private @Nullable TreeBatch uploading;
    private int sentModelCount = NO_MODELS_SENT;
    private @Nullable GameFrame game;
    private @Nullable MergedDepthPass merge;
    private AlphaCuts cuts = AlphaCuts.OWN;
    private int uploaded;
    private long frameCount;
    private boolean isFramePending = true;
    private boolean hasFarFrame;
    private boolean isTerrainDrawn;
    private boolean isStopped;

    FarRenderer(Gpu gpu, DepthConvention depth, DimensionRuntime runtime, ClientBakery baking,
            ModelPublisher models, GeometryArena arena, FarTarget target, FarFrame frame, NearMaskPass mask,
            NearSectionTable nearSections, OpaquePass opaque, TranslucentPass translucent, CompositePass composite,
            FarOverlays overlays, IndirectCommands indirect, int levelHeightBlocks, int nodeCapacity,
            @Nullable ArenaCeilingWatch ceilingWatch) {
        this.gpu = gpu;
        this.depth = depth;
        this.levelHeightBlocks = levelHeightBlocks;
        this.runtime = runtime;
        this.baking = baking;
        this.models = models;
        this.arena = arena;
        this.target = target;
        this.frame = frame;
        this.mask = mask;
        this.nearSections = nearSections;
        this.opaque = opaque;
        this.translucent = translucent;
        this.composite = composite;
        this.overlays = overlays;
        this.indirect = indirect;
        this.ceilingWatch = ceilingWatch;
        draw = new FarDraw(gpu, depth, baking.variantDraw(), arena, models, frame, nearSections, target,
                overlays.getBeams());
        shadow = FarShadow.create(gpu, draw.getShadowQuads());
        lodShadow = LodShadowMap.create(gpu, target.getDepth().getFormat(), baking.variantDraw());
        shadowNearSections = NearSectionTable.createShadow(gpu);
        occlusion = new OcclusionReads(gpu, depth);
        tree = TreeManager.start(new FarBuilds(() -> meshes),
                new TreeExtent(runtime.getFrame(), Math.ceilDiv(levelHeightBlocks, FarDistance.BLOCKS_PER_TOP_LEVEL_CELL),
                        runtime.getLowestStoredLevel()), nodeCapacity);
    }

    static void wire(FarRenderer renderer, Minecraft client, DimensionRuntime runtime,
            EminusInstance instance, ClientBakery baking) {
        renderer.meshes = MeshWiring.service(client, runtime, instance, baking, renderer.tree);
        runtime.listenTo(renderer.tree);
        Eminus.LOGGER.info("Far renderer started for {}", runtime.getIdentity().dimension());
    }

    public long getArenaBytes() {
        return arena.committedBytes();
    }

    public @Nullable ArenaCeilingWatch getCeilingWatch() {
        return ceilingWatch;
    }

    public boolean areLeavesSeeThrough() {
        return baking.areLeavesSeeThrough();
    }

    public GrassAndFlowers getGrassAndFlowers() {
        return baking.grassAndFlowers();
    }

    public static boolean shouldRecreate(Settings built, Settings updated) {
        return !meshed(built.lodQuality()).equals(meshed(updated.lodQuality()));
    }

    public static boolean shouldResize(Settings built, Settings updated) {
        return built.farRenderCells() != updated.farRenderCells() || built.detailDistance() != updated.detailDistance();
    }

    public void resize(Minecraft client, Settings settings) {
        gpu.assertRenderThread();
        FarSizing sizing = FarSizing.of(client, gpu, gpu.readFreeBytes(), arena.committedBytes(),
                runtime.getLowestStoredLevel(), settings, levelHeightBlocks);
        if (sizing.arenaBytes() != ArenaSizing.REFUSED) {
            arena.resize(sizing.arenaBytes());
        }
        ceilingWatch = sizing.ceilingWatch(arena.getTargetBytes());
        tree.resize(sizing.nodeCapacity());
    }

    public void retexture(LodQuality quality) {
        gpu.assertRenderThread();
        int firstMip = atlasFirstMip(quality);
        if (firstMip != models.getAtlas().getFirstMip()) {
            models.retexture(firstMip);
        }
    }

    private static LodQuality meshed(LodQuality quality) {
        return quality.withFullTextures(true);
    }

    static int atlasFirstMip(LodQuality quality) {
        return Integer.getInteger(ATLAS_FIRST_MIP_PROPERTY, quality.atlasFirstMip());
    }

    public void captureLevelProjection(Matrix4fc levelProjection, Matrix4fc cameraProjection) {
        levelMatrices.captureProjection(levelProjection, cameraProjection);
    }

    public void captureLevelView(Matrix4fc levelView) {
        levelMatrices.captureView(levelView);
    }

    public boolean isDetailLimited() {
        return !isStopped && (arena.isUnderPressure() || tree.isHorizonBounded());
    }

    public boolean isCovering(GameFog gameFog, int renderDistanceChunks) {
        if (isStopped) {
            return false;
        }

        return !CompositeFog.isSkipped(gameFog.environmentalEnd(), renderDistanceChunks * FarDistance.BLOCKS_PER_CHUNK);
    }

    public float fogAdaptWeight(float environmentalEnd, int renderDistanceChunks, double eyeY, ClientLevel level) {
        return isStopped ? 0.0F : CompositeFog.adaptWeight(environmentalEnd,
                reachBlocks(renderDistanceChunks, eyeY, level), SettingsService.get().getSettings().farRenderCells());
    }

    public void frame(Minecraft client) {
        if (!tryStep(client) || game == null) {
            return;
        }

        Texture main = gpu.getMainColor();
        Texture mainDepth = gpu.getMainDepth();
        if (hasFarFrame && (isTerrainDrawn || overlays.hasOverlays())) {
            drawMask();
            Texture lightmap = gpu.getLightmap();
            Sampler atlas = FarQuads.atlasSampler(game.terrainFilter());
            opaque.draw(target, arena, models, lightmap, atlas, indirect.getBuffer(),
                    isTerrainDrawn ? commands.getSolidCount() : 0, isTerrainDrawn ? commands.getOpaqueCount() : 0,
                    frame.getBuffer(), nearSections.getTexels());
            buildOcclusion();
            if (isTerrainDrawn) {
                translucent.draw(target, arena, models, lightmap, atlas, indirect.getBuffer(), commands.getOpaqueCount(),
                        commands.getTranslucentCount(), frame.getBuffer(), nearSections.getTexels());
            }
            overlays.drawFar(target, farViewProjection, levelMatrices.getView(), game);
            composite.draw(target, main, mainDepth, farViewProjection, gameViewProjection, fog, fogColor);
        }
        overlays.drawNear(main, mainDepth, gameViewProjection, levelMatrices.getView(), game,
                NearPlane.blocks(game.renderDistanceChunks()));
    }

    public @Nullable FarDraw packFrame(Minecraft client) {
        if (!tryStep(client) || !isTerrainDrawn) {
            return null;
        }

        drawMask();
        return draw;
    }

    public void mergeOpaqueDepth(Matrix4fc gameInverse, Matrix4fc farInverse, float handDepth) {
        mergePass().draw(target.mergedOpaqueDepth(), gpu.getMainDepth(), target.opaqueDepth(), gameInverse,
                farInverse, handDepth);
    }

    public void mergeDepth(Matrix4fc gameInverse, Matrix4fc farInverse, float handDepth) {
        mergePass().draw(target.mergedDepth(), gpu.getMainDepth(), target.getDepth(), gameInverse, farInverse,
                handDepth);
    }

    private MergedDepthPass mergePass() {
        MergedDepthPass pass = merge;
        if (pass == null) {
            pass = MergedDepthPass.create(gpu, depth);
            merge = pass;
        }
        return pass;
    }

    public void buildOcclusion() {
        occlude(target.getDepth(), OcclusionReads.OWN_DEPTH_GUARD_PIXELS);
    }

    public void buildOccluderOcclusion(@Nullable Texture screenProbe) {
        GameFrame current = game;
        if (current == null) {
            return;
        }

        Texture depth = target.occluderDepth();
        mask.draw(depth, target.getColor(), gpu.getMainDepth(), screenProbe, farViewProjection, gameViewProjection);
        opaque.drawOccluders(target, depth, arena, models, gpu.getLightmap(),
                FarQuads.atlasSampler(current.terrainFilter()), indirect.getBuffer(), commands.getSolidCount(),
                frame.getBuffer());
        occlude(depth, OcclusionReads.OCCLUDER_GUARD_PIXELS);
    }

    private void occlude(Texture depth, int guardPixels) {
        opaque.buildPyramid(depth);
        Texture level = opaque.readLevel();
        GameFrame current = game;
        if (level != null && current != null) {
            occlusion.request(level, target.getWidthPixels(), target.getHeightPixels(), guardPixels, farViewProjection,
                    current.eyeX(), current.eyeY(), current.eyeZ(), frameCount);
        }
    }

    public FarDraw getFarDraw() {
        return draw;
    }

    public @Nullable FarShadow shadowFrame(Minecraft client, Matrix4fc shadowView, Matrix4fc shadowProjection) {
        if (!tryStep(client) || !isTerrainDrawn || game == null) {
            return null;
        }

        fillNearSections(shadowNearSections, client, Objects.requireNonNull(client.level,
                "a shadow frame steps with a level"), game);
        return shadow.tryWrite(order.getMeshes(), order.getTranslucent(), renderList::borderFaces, arena, runtime.getFrame(),
                game, models.getAtlas(), shadowNearSections, farViewProjection, shadowView,
                shadowProjection) ? shadow : null;
    }

    public @Nullable LodShadowMap drawLodShadow(Minecraft client, Matrix4fc shadowView, Matrix4fc shadowProjection,
            int resolutionTexels, boolean areWideMapsRead) {
        if (!tryStep(client) || !isTerrainDrawn || game == null) {
            return clearLodShadow();
        }

        GameFrame current = game;
        int wideReachBlocks = areWideMapsRead ? WideShadowReach.blocks(SettingsService.get().getSettings(),
                FarProjection.focalPixels(client.options.fov().get(), gpu.getMainColor().getHeightTexels()))
                : WideShadowReach.NONE;
        return lodShadow.tryWrite(order.getMeshes(), renderList::borderFaces, arena, runtime.getFrame(), current, models,
                farViewProjection, shadowView, shadowProjection, resolutionTexels,
                wideReachBlocks)
                && lodShadow.tryDraw(arena, models, FarQuads.atlasSampler(current.terrainFilter()), resolutionTexels)
                ? lodShadow : clearLodShadow();
    }

    public @Nullable LodShadowMap clearLodShadow() {
        return lodShadow.tryClear() ? lodShadow : null;
    }

    public void newFrame() {
        isFramePending = true;
    }

    public void cutWith(AlphaCuts drawn) {
        cuts = drawn;
    }

    private void drawMask() {
        FarQuads.reserveIndices();
        mask.draw(target.getDepth(), target.getColor(), gpu.getMainDepth(), null, farViewProjection, gameViewProjection);
    }

    // The shadow pass runs before the main pass: a second step would upload a second batch and post a second walk.
    private boolean tryStep(Minecraft client) {
        gpu.assertRenderThread();
        if (isStopped) {
            return false;
        }

        if (isFramePending) {
            isFramePending = false;
            hasFarFrame = false;
            isTerrainDrawn = false;
            stepFrame(client);
        }
        return true;
    }

    private void stepFrame(Minecraft client) {
        uploadBatch();
        Texture main = gpu.getMainColor();
        target.resize(main.getWidthTexels(), main.getHeightTexels());

        GameFrame game = GameFrames.read(client);
        this.game = game;
        project(game, main);
        Settings settings = SettingsService.get().getSettings();
        postWalk(client, game, main, settings);

        ClientLevel level = Objects.requireNonNull(client.level, "a far frame steps with a level");
        overlays.update(runtime, level, game);
        updateFog(game, level, settings);
        if (fog.shouldSkip()) {
            return;
        }

        hasFarFrame = true;
        order.update(renderList, runtime.getFrame(), game.eyeX(), game.eyeY(), game.eyeZ());
        if (!tryWriteCommands(game)) {
            return;
        }

        fillNearSections(nearSections, client, level, game);
        writeFrame(game, settings);
        isTerrainDrawn = true;
    }

    private void uploadBatch() {
        models.publish();
        sendCoveredModels();
        TreeBatch batch = tree.getBatches().getPublished();
        if (batch != null) {
            upload(batch);
        }
    }

    private void sendCoveredModels() {
        int covered = models.getCoveredModelCount();
        if (covered != sentModelCount) {
            sentModelCount = covered;
            tree.modelsCovered(covered);
        }
    }

    private void project(GameFrame game, Texture main) {
        projection.projection(NearPlane.blocks(game.renderDistanceChunks()), game.fovDegrees(), levelMatrices.getFold(),
                main.getWidthTexels(), main.getHeightTexels(), farProjection);
        farViewProjection.set(farProjection).mul(levelMatrices.getView());
        FarProjection.gameViewProjection(levelMatrices.getProjection(), levelMatrices.getView(), gameViewProjection);
    }

    private void postWalk(Minecraft client, GameFrame game, Texture main, Settings settings) {
        frameCount++;
        Quaternionf rotation = game.cameraRotation().getNormalizedRotation(new Quaternionf());
        float marginRadians = turnMargin.frame(rotation);
        Matrix4f walkViewProjection = projection.walkViewProjection(NearPlane.blocks(game.renderDistanceChunks()),
                game.fovDegrees(), marginRadians, levelMatrices.getFold(), levelMatrices.getView(),
                main.getWidthTexels(), main.getHeightTexels(), new Matrix4f());

        ClientLevel level = Objects.requireNonNull(client.level, "a far frame steps with a level");
        tree.frame(new CameraFrame(game.eyeX(), game.eyeY(), game.eyeZ(), walkViewProjection,
                FarProjection.focalPixels(client.options.fov().get(), main.getHeightTexels()),
                FarProjection.focalPixels(game.fovDegrees(), main.getHeightTexels()), settings.farRenderCells(),
                settings.detailDistance().getSubdivisionPixels(), arena.isUnderPressure(), arena.isPastLowWater(),
                frameCount, rotation, marginRadians,
                NearFields.read(level, game.eyeX(), game.eyeY(), game.eyeZ(), game.renderDistanceChunks())));
    }

    private void updateFog(GameFrame game, ClientLevel level, Settings settings) {
        GameFog gameFog = game.fog();
        int renderDistanceChunks = game.renderDistanceChunks();
        float nearBlocks = renderDistanceChunks * FarDistance.BLOCKS_PER_CHUNK;
        int keptChunks = renderDistanceChunks + ClientSession.CLIENT_EXTRA_CHUNKS;
        fog = CompositeFog.of(settings.hasFog(), settings.hasFade(), gameFog.environmentalStart(),
                gameFog.environmentalEnd(), nearBlocks, reachBlocks(renderDistanceChunks, game.eyeY(), level),
                NearReach.horizontalBlocks(keptChunks), settings.farRenderCells());
        fogColor = gameFog.color();
    }

    private static float reachBlocks(int renderDistanceChunks, double eyeY, ClientLevel level) {
        return NearReach.blocks(renderDistanceChunks + ClientSession.CLIENT_EXTRA_CHUNKS, eyeY, level.getMinY(),
                level.getMinY() + level.getHeight());
    }

    private boolean tryWriteCommands(GameFrame game) {
        commands.write(order.getMeshes(), order.getTranslucent(), renderList::borderFaces, arena, runtime.getFrame(),
                drawFrustum.set(farViewProjection),
                NearBox.around(NearSections.section(Mth.floor(game.eyeX())),
                        NearSections.section(Mth.floor(game.eyeZ())),
                        game.renderDistanceChunks() + ClientSession.CLIENT_EXTRA_CHUNKS),
                occlusion.current(frameCount, game.eyeX(), game.eyeY(), game.eyeZ()), game.eyeX(), game.eyeY(),
                game.eyeZ());
        if (commands.getCount() == 0) {
            return false;
        }

        if (indirect.getCapacity() < commands.getCapacity()) {
            indirect.close();
            indirect = IndirectCommands.create(gpu, commands.getCapacity());
        }

        indirect.write(commands);
        return true;
    }

    private void writeFrame(GameFrame game, Settings settings) {
        frame.write(farViewProjection, levelMatrices.getView(), runtime.getFrame().getMinBlockY(),
                models.getAtlas(), nearSections.getSections(), game.shade(), game.hasSmoothLighting(), game.hasRgss(),
                game.anisotropy(), CameraOrigin.of(game.eyeX(), game.eyeY(), game.eyeZ()), target.getWidthPixels(),
                target.getHeightPixels(), cuts);
        draw.frame(indirect.getBuffer(), commands.getOpaqueCount(), commands.getTranslucentCount(), gpu.getLightmap(),
                FarQuads.atlasSampler(game.terrainFilter()), farProjection, levelMatrices.getView(),
                FarDistance.cellsToBlocks(settings.farRenderCells()));
    }

    private void upload(TreeBatch batch) {
        if (batch != uploading) {
            uploading = batch;
            uploaded = 0;
            arena.evict(batch.getEvicted());
        }

        List<CellMesh> batchMeshes = batch.meshes();
        uploaded = arena.accept(batchMeshes, uploaded, (key, isKept) -> tree.refused(key, batch.getRequest(key), isKept));
        if (uploaded < batchMeshes.size()) {
            return;
        }

        takeRenderList(batch);
    }

    private void takeRenderList(TreeBatch batch) {
        RenderList walked = batch.getRenderList();
        if (walked != null) {
            renderList = walked;
            CameraFrame walkedWith = walked.walkedWith();
            if (walkedWith != null) {
                turnMargin.drawn(walkedWith);
            }
        }

        tree.getBatches().take();
        uploading = null;
    }

    public CompletableFuture<FarState> state() {
        gpu.assertRenderThread();
        String dimension = runtime.getIdentity().dimension();
        ArenaState arenaState = arena.state();
        IngestService ingest = runtime.getIngest();
        int ingestQueued = ingest == null ? 0 : ingest.getQueuedCount();
        int pendingBlockChangeCount = ingest == null ? 0 : ingest.getPendingBlockChangeCount();

        return tree.snapshot().thenApply(treeState ->
                new FarState(dimension, arenaState, treeState, ingestQueued, pendingBlockChangeCount));
    }

    public CompletableFuture<List<long[]>> describe(int blockX, int blockY, int blockZ) {
        gpu.assertRenderThread();
        List<long[]> rows = new ArrayList<>(DetailLevel.COUNT);

        for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
            long key = runtime.getFrame().keyAt(level, blockX, blockY, blockZ);
            MeshSlot slot = arena.getSlot(key);
            long[] row = new long[NodeRow.FIELD_COUNT];
            row[NodeRow.LEVEL] = level;
            row[NodeRow.CELL_X] = CellKey.x(key);
            row[NodeRow.CELL_Y] = CellKey.y(key);
            row[NodeRow.CELL_Z] = CellKey.z(key);
            row[NodeRow.SLOT_PRESENT] = slot == null ? 0 : 1;
            row[NodeRow.SLOT_QUADS] = slot == null ? 0 : slot.quadCount();
            row[NodeRow.SLOT_SEGMENT] = slot == null ? -1 : slot.segment();
            rows.add(row);
        }

        return tree.describe(rows);
    }

    public CompletableFuture<Map<String, Long>> getChurn() {
        return tree.churn();
    }

    @Override
    public void close() {
        gpu.assertRenderThread();
        isStopped = true;
        runtime.stopListening();
        tree.stop();
        meshes.drop();
        baking.stop();

        indirect.close();
        shadow.close();
        lodShadow.close();
        occlusion.close();
        overlays.close();
        composite.close();
        if (merge != null) {
            merge.close();
        }
        opaque.close();
        mask.close();
        nearSections.close();
        shadowNearSections.close();
        frame.close();
        target.close();
        models.close();
        arena.close();
        gpu.close();
        Eminus.LOGGER.info("Far renderer stopped for {}", runtime.getIdentity().dimension());
    }

    private void fillNearSections(NearSectionTable table, Minecraft client, ClientLevel level, GameFrame game) {
        int renderDistanceChunks = game.renderDistanceChunks();
        table.fill(client.levelRenderer, game.sectionFadeMillis(), order.getMeshes(), runtime.getFrame(),
                NearSections.section(Mth.floor(game.eyeX())), NearSections.section(Mth.floor(game.eyeY())),
                NearSections.section(Mth.floor(game.eyeZ())), renderDistanceChunks,
                renderDistanceChunks + ClientSession.CLIENT_EXTRA_CHUNKS, level.getMinSectionY(), level.getSectionsCount());
    }
}
