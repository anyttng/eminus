package com.eminus.render.far.client;

import java.util.ArrayList;
import java.util.List;

import com.eminus.beam.client.BeamPass;
import com.eminus.box.BoxRegistry;
import com.eminus.box.client.BoxPass;
import com.eminus.frame.client.GameFrame;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.texture.Texture;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.client.pass.FarTarget;
import com.eminus.session.DimensionRuntime;

import net.minecraft.client.multiplayer.ClientLevel;

import org.joml.Matrix4fc;

final class FarOverlays implements AutoCloseable {
    private final BoxPass boxes;
    private final BeamPass beams;

    private FarOverlays(BoxPass boxes, BeamPass beams) {
        this.boxes = boxes;
        this.beams = beams;
    }

    static FarOverlays create(Gpu gpu, DepthConvention depth) {
        return new FarOverlays(BoxPass.create(gpu, depth), BeamPass.create(gpu, depth));
    }

    List<Pipeline> pipelines() {
        List<Pipeline> pipelines = new ArrayList<>(boxes.pipelines());
        pipelines.add(beams.getPipeline());
        return pipelines;
    }

    BeamPass getBeams() {
        return beams;
    }

    boolean hasOverlays() {
        return boxes.hasBoxes() || beams.isDrawingAny();
    }

    void update(DimensionRuntime runtime, ClientLevel level, GameFrame game) {
        boxes.update(BoxRegistry.get(), runtime.getIdentity().dimension());
        beams.update(runtime.getBeams(), level, game);
    }

    void drawFar(FarTarget target, Matrix4fc farViewProjection, Matrix4fc view, GameFrame game) {
        boxes.drawFar(target, farViewProjection, view, game);
        beams.draw(target, farViewProjection, game);
    }

    void drawNear(Texture color, Texture depth, Matrix4fc gameViewProjection, Matrix4fc view, GameFrame game,
            float nearPlane) {
        boxes.drawNear(color, depth, gameViewProjection, view, game, nearPlane);
    }

    @Override
    public void close() {
        beams.close();
        boxes.close();
    }
}
