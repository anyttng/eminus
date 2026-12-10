package com.eminus.compat.iris;

import java.util.function.Consumer;

import com.eminus.gpu.pass.Pass;

import com.mojang.renderpearl.api.textures.GpuTextureView;

import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.RenderFramebuffer;

import org.joml.Matrix4fc;

interface PackForm {
    record Target(RenderFramebuffer framebuffer, GpuTextureView depth, int widthPixels, int heightPixels) {
    }

    ProgramSource getSource();

    boolean canDraw();

    void draw(Target target, Matrix4fc view, Matrix4fc projection, GpuTextureView lightmap, Consumer<Pass> commands);

    void release();
}
