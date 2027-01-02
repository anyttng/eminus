package com.eminus.render.far.client.shadow;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.BiConsumer;

import com.eminus.cell.CellFrame;
import com.eminus.frame.client.GameFrame;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.model.client.ModelAtlas;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.far.shadow.ShadowSquare;
import com.eminus.render.far.shadow.SnappedLightView;
import com.eminus.render.far.shadow.WideShadowMaps;

import it.unimi.dsi.fastutil.longs.Long2IntFunction;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

public final class WideLodShadows implements AutoCloseable {
    private static final String LABEL = "eminus-lod-shadow-wide";
    private static final Set<TextureUsage> USAGE = EnumSet.of(TextureUsage.ATTACHMENT, TextureUsage.SAMPLED);
    private static final int MIP_COUNT = 1;
    private static final double CLEARED_DEPTH = 1.0;

    private static final class Square {
        private final FarShadow casters;
        private final SnappedLightView light = new SnappedLightView();
        private final Matrix4f projection = new Matrix4f();
        private final Matrix4f placed = new Matrix4f();
        private boolean hasCasters;

        private Square(FarShadow casters) {
            this.casters = casters;
        }
    }

    private final Gpu gpu;
    private final Format depthFormat;
    private final ShadowQuads quads;
    private final int maxSideTexels;
    private final List<Square> squares = new ArrayList<>();

    private int count;
    private int reachBlocks;
    private int sideTexels;
    private @Nullable Texture depth;

    WideLodShadows(Gpu gpu, Format depthFormat, ShadowQuads quads) {
        this.gpu = gpu;
        this.depthFormat = depthFormat;
        this.quads = quads;
        this.maxSideTexels = gpu.getMaxTextureSideTexels(depthFormat);
    }

    void write(List<MeshSummary> meshes, Long2IntFunction borderFaces, MeshSlots slots, CellFrame cells,
            GameFrame game, ModelAtlas atlas, NearSectionTable near, Matrix4fc cameraViewProjection,
            Matrix4fc firstView, Matrix4fc firstProjection, int resolutionTexels, int wideReachBlocks) {
        boolean isZeroToOne = gpu.getCapabilities().isDepthZeroToOne();
        float firstHalfWidthBlocks = 1.0F / firstProjection.m00();
        WideShadowMaps maps = WideShadowMaps.of(firstHalfWidthBlocks, wideReachBlocks, resolutionTexels,
                maxSideTexels);
        count = maps.getCount();
        reachBlocks = wideReachBlocks;
        sideTexels = maps.getSideTexels();

        Matrix4fc innerView = firstView;
        float innerHalfWidthBlocks = firstHalfWidthBlocks;
        boolean isInnerWhole = WideShadowMaps.isReachingInDepth(firstView, firstProjection, isZeroToOne,
                wideReachBlocks);
        for (int map = 0; map < count; map++) {
            Square square = square(map);
            float filterReachBlocks = maps.getFilterReachBlocks(map);
            square.light.snapWide(firstView, maps.getTexelBlocks(map), game.eyeX(), game.eyeY(), game.eyeZ());
            maps.projection(map, isZeroToOne, square.projection);
            maps.place(map, square.projection, square.placed);
            ShadowSquare.Inner inner = isInnerWhole
                    ? new ShadowSquare.Inner(innerView, innerHalfWidthBlocks - filterReachBlocks) : null;
            square.hasCasters = square.casters.tryWrite(meshes, List.of(), borderFaces, slots, cells, game, atlas,
                    near, cameraViewProjection, new ShadowSquare(square.light.getView(), square.projection,
                            square.placed, Math.max(filterReachBlocks, ShadowSquare.SAMPLE_REACH_BLOCKS), inner));

            innerView = square.light.getView();
            innerHalfWidthBlocks = maps.getHalfWidthBlocks(map);
            isInnerWhole = true;
        }
    }

    void draw(BiConsumer<Pass, FarShadow> drawCasters) {
        if (count == 0) {
            closeDepth();
            return;
        }

        Texture target = target();
        for (int map = 0; map < count; map++) {
            Square square = squares.get(map);
            try (Pass pass = gpu.pass(PassSpec.depthOnly(LABEL, target, OptionalDouble.of(CLEARED_DEPTH))
                    .within(new PassSpec.Area(map * sideTexels, 0, sideTexels, sideTexels)))) {
                if (square.hasCasters) {
                    drawCasters.accept(pass, square.casters);
                }
            }
        }
    }

    void clear() {
        if (depth != null) {
            gpu.pass(PassSpec.depthOnly(LABEL, depth, OptionalDouble.of(CLEARED_DEPTH))).close();
        }
    }

    public int getCount() {
        return count;
    }

    public int getReachBlocks() {
        return reachBlocks;
    }

    public int getMaxSideTexels() {
        return maxSideTexels;
    }

    public @Nullable Texture getDepth() {
        return depth;
    }

    public Matrix4fc getView(int map) {
        return squares.get(map).casters.getView();
    }

    public Matrix4fc getProjection(int map) {
        return squares.get(map).casters.getProjection();
    }

    private Square square(int map) {
        if (map == squares.size()) {
            squares.add(new Square(FarShadow.create(gpu, quads)));
        }
        return squares.get(map);
    }

    private Texture target() {
        int widthTexels = count * sideTexels;
        if (depth != null && depth.getWidthTexels() == widthTexels && depth.getHeightTexels() == sideTexels) {
            return depth;
        }

        closeDepth();
        depth = gpu.texture(LABEL, USAGE, depthFormat, widthTexels, sideTexels, MIP_COUNT);
        return depth;
    }

    private void closeDepth() {
        if (depth != null) {
            depth.close();
            depth = null;
        }
    }

    @Override
    public void close() {
        squares.forEach(square -> square.casters.close());
        closeDepth();
    }
}
