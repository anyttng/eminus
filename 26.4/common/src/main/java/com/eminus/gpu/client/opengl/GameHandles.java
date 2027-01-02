package com.eminus.gpu.client.opengl;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.eminus.gpu.Format;
import com.eminus.gpu.Location;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.mixin.accessor.FrontendGpuDeviceAccessor;
import com.eminus.mixin.accessor.GlDeviceAccessor;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.backend.opengl.FrameBufferAttachment;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;

public final class GameHandles {
    static final int GAME_TRACKED_TEXTURE_UNIT_COUNT = 12;

    private static final int LAYER_COUNT = 1;
    private static final boolean IS_LIGHTMAP_HALF_TEXEL = true;
    private static final String MAIN_COLOR = "the main target always has a color texture";
    private static final String MAIN_DEPTH = "the main target always has a depth texture";

    private GameHandles() {
    }

    record Handle(Object owner, int id) {
    }

    static Handle mainColor() {
        return handle(Objects.requireNonNull(getTarget().getColorTextureView(), MAIN_COLOR));
    }

    static Handle mainDepth() {
        return handle(Objects.requireNonNull(getTarget().getDepthTextureView(), MAIN_DEPTH));
    }

    static Handle lightmap() {
        return handle(Minecraft.getInstance().gameRenderer.lightmap());
    }

    static boolean isDepthReversed() {
        return DepthStencilState.DEFAULT.depthTest() == CompareOp.GREATER_THAN_OR_EQUAL;
    }

    static boolean isLightmapHalfTexel() {
        return IS_LIGHTMAP_HALF_TEXEL;
    }

    public static Optional<String> resource(Location file) throws IOException {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
                .getResource(Identifier.fromNamespaceAndPath(file.namespace(), file.path()));
        return resource.isPresent() ? Optional.of(resource.get().readAllAsString()) : Optional.empty();
    }

    static RuntimeException outOfMemory(String message) {
        return new GpuOutOfMemoryException(message);
    }

    private static RenderTarget getTarget() {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }

    private static Handle handle(GpuTextureView view) {
        return new Handle(view, ((FrameBufferAttachment) view).glId());
    }

    private static GlStateManager state() {
        GpuDeviceBackend backend = ((FrontendGpuDeviceAccessor) RenderSystem.getDevice()).eminus$backend();
        return ((GlDeviceAccessor) backend).eminus$stateManager();
    }

    static Optional<OpenGlTexture.DeviceTexture> createDeviceTexture(String label, Set<TextureUsage> usage, Format format,
            int widthTexels, int heightTexels, int mipCount) {
        GpuDevice device = RenderSystem.getDevice();
        GpuTexture texture = device.createTexture(label, GameTypes.textureUsage(usage), GameTypes.format(format),
                widthTexels, heightTexels, LAYER_COUNT, mipCount);
        GpuTextureView view = device.createTextureView(texture);
        return Optional.of(new OpenGlTexture.DeviceTexture(handle(view), () -> {
            view.close();
            texture.close();
        }));
    }

    static int genTexture() {
        return state()._genTexture();
    }

    static void deleteTexture(int id) {
        state()._deleteTexture(id);
    }

    static void activeTexture(int unit) {
        state()._activeTexture(GL13C.GL_TEXTURE0 + unit);
    }

    static void bindTexture(int id) {
        state()._bindTexture(id);
    }

    static void bindFramebuffer(int framebuffer) {
        state()._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, framebuffer);
    }

    static void bindFramebuffers(int read, int draw) {
        state()._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read);
        state()._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, draw);
    }

    static void deleteFramebuffer(int framebuffer) {
        state()._glDeleteFramebuffers(framebuffer);
    }

    static void viewport(int x, int y, int widthPixels, int heightPixels) {
        GL11C.glViewport(x, y, widthPixels, heightPixels);
    }

    static void scissor(int x, int y, int widthPixels, int heightPixels) {
        state()._enableScissorTest();
        GL11C.glScissor(x, y, widthPixels, heightPixels);
    }

    static void scissor(boolean isEnabled, int x, int y, int widthPixels, int heightPixels) {
        GL11C.glScissor(x, y, widthPixels, heightPixels);
        if (isEnabled) {
            state()._enableScissorTest();
        } else {
            state()._disableScissorTest();
        }
    }

    static void colorMask(int index, int mask) {
        state()._colorMask(index, mask);
    }

    static void depthTest(int function, boolean isWriting) {
        state()._enableDepthTest();
        state()._depthFunc(function);
        state()._depthMask(isWriting);
    }

    static void noDepthTest() {
        state()._disableDepthTest();
        state()._depthMask(false);
    }

    static void depthMask(boolean isWriting) {
        state()._depthMask(isWriting);
    }

    static void blend(int index, int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha) {
        state()._enableBlend(index);
        state()._blendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
        state()._blendEquationSeparate(GL14C.GL_FUNC_ADD, GL14C.GL_FUNC_ADD);
    }

    static void noBlend(int index) {
        state()._disableBlend(index);
    }

    static void fillBothFaces() {
        state()._disableCull();
        state()._disablePolygonOffset();
        GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
    }
}
