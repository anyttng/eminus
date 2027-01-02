package com.eminus.render.far.replay;

import com.eminus.render.far.DrawCommands;
import com.eminus.render.far.MeshOrder;
import com.eminus.render.tree.output.RenderList;

import org.joml.FrustumIntersection;

public final class CurrentCode implements FrameCandidate {
    private static final int START_COMMANDS = 32768;

    private final String name;
    private final MeshOrder order = new MeshOrder();
    private final DrawCommands commands = new DrawCommands(START_COMMANDS);
    private final FrustumIntersection frustum = new FrustumIntersection();

    public CurrentCode(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public void sort(FrameScene scene, RenderList list) {
        order.update(list, scene.frame(), scene.eyeX(), scene.eyeY(), scene.eyeZ());
    }

    @Override
    public void write(FrameScene scene) {
        commands.write(order.getMeshes(), order.getTranslucent(), scene.list()::borderFaces, scene.held()::get,
                scene.frame(), frustum.set(scene.farViewProjection()), scene.near(), scene.occlusion(), scene.eyeX(),
                scene.eyeY(), scene.eyeZ());
    }

    @Override
    public WrittenCommands read() {
        return WrittenCommands.of(commands);
    }
}
