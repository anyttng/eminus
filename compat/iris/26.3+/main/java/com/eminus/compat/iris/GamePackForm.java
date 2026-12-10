package com.eminus.compat.iris;

import java.util.function.Consumer;
import java.util.function.Function;

import com.eminus.gpu.GameObjects;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.texture.Texture;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

final class GamePackForm implements PackForm {
    private static final String NOT_DRAWN = "a pack program on the game's GPU path does not draw yet";
    private static final boolean CAN_DRAW = false;

    private final GameObjects objects;
    private final GamePackLink linked;

    private GamePackForm(GameObjects objects, GamePackLink linked) {
        this.objects = objects;
        this.linked = linked;
    }

    static @Nullable GamePackForm link(GameObjects objects, PackProgram.LinkRequest request,
            Function<ProgramSource, RenderFramebuffer> framebufferOf,
            Function<RenderFramebuffer, GpuTextureView> depthOf) {
        GamePackLink linked = GamePackLink.link(objects, request, framebufferOf, depthOf);
        return linked == null ? null : new GamePackForm(objects, linked);
    }

    @Override
    public ProgramSource getSource() {
        return linked.source();
    }

    @Override
    public GpuTextureView viewOf(Texture texture) {
        return (GpuTextureView) objects.view(texture);
    }

    @Override
    public boolean canDraw() {
        return CAN_DRAW;
    }

    @Override
    public void draw(Target target, Matrix4fc view, Matrix4fc projection, GpuTextureView lightmap,
            Consumer<Pass> commands) {
        throw new UnsupportedOperationException(NOT_DRAWN);
    }

    @Override
    public void release() {
        linked.close();
    }
}
