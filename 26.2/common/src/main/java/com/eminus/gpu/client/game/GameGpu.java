package com.eminus.gpu.client.game;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import com.eminus.gpu.Capabilities;
import com.eminus.gpu.Foreign;
import com.eminus.gpu.Format;
import com.eminus.gpu.GameObjects;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Sparse;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.Readback;
import com.eminus.gpu.buffer.Staging;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.client.game.resource.GameBuffer;
import com.eminus.gpu.client.game.resource.GameReadback;
import com.eminus.gpu.client.game.resource.GameStaging;
import com.eminus.gpu.client.game.resource.GameTexelView;
import com.eminus.gpu.client.game.resource.GameTexture;
import com.eminus.gpu.client.game.resource.GameTypes;
import com.eminus.gpu.compute.Compute;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.mixin.accessor.GpuDeviceAccessor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.GpuDeviceBackend;
import com.mojang.blaze3d.textures.GpuTexture;

import net.minecraft.client.Minecraft;

public final class GameGpu implements Gpu {
    private static final int LAYER_COUNT = 1;
    private static final int BASE_LAYER = 0;
    private static final boolean IS_LIGHTMAP_HALF_TEXEL = true;
    private static final String MAIN_COLOR = "the main target always has a color texture";
    private static final String MAIN_DEPTH = "the main target always has a depth texture";

    private final GpuDevice device;
    private final Capabilities capabilities;
    private final List<GamePipeline> pipelines = new ArrayList<>();

    private GameGpu(GpuDevice device, Capabilities capabilities) {
        this.device = device;
        this.capabilities = capabilities;
    }

    public static GameGpu create() {
        RenderSystem.assertOnRenderThread();
        GpuDevice device = RenderSystem.getDevice();
        DeviceInfo info = device.getDeviceInfo();
        DeviceReading reading = DeviceReading.read(device);

        return new GameGpu(device, new Capabilities(info.backendName(), info.isZZeroToOne(),
                DepthStencilState.DEFAULT.depthTest() == CompareOp.GREATER_THAN_OR_EQUAL, IS_LIGHTMAP_HALF_TEXEL,
                info.features().drawIndirect(), info.features().multiDrawIndirect(), false,
                info.features().persistentMapping(), info.limits().maxMemoryAllocationSize(),
                reading.texelElements(), reading.freeBytes()));
    }

    public static void reserveQuadIndices(int maxIndexCount) {
        RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxIndexCount);
    }

    public static String backendName() {
        RenderSystem.assertOnRenderThread();
        return RenderSystem.getDevice().getDeviceInfo().backendName();
    }

    public static OptionalLong readDeviceFreeBytes() {
        RenderSystem.assertOnRenderThread();
        return DeviceReading.read(RenderSystem.getDevice()).freeBytes();
    }

    @Override
    public Capabilities getCapabilities() {
        return capabilities;
    }

    @Override
    public int getMaxTextureSideTexels(Format format) {
        return device.getDeviceInfo().limits().maxTextureSizeForFormat(GameTypes.format(format));
    }

    @Override
    public void assertRenderThread() {
        RenderSystem.assertOnRenderThread();
    }

    @Override
    public Buffer buffer(String label, Set<BufferUsage> usage, long bytes) {
        return new GameBuffer(device.createBuffer(() -> label, GameTypes.bufferUsage(usage), bytes));
    }

    @Override
    public Buffer buffer(String label, Set<BufferUsage> usage, ByteBuffer data) {
        return new GameBuffer(device.createBuffer(() -> label, GameTypes.bufferUsage(usage), data));
    }

    @Override
    public void write(Buffer target, long offset, ByteBuffer data) {
        GpuBuffer buffer = ((GameBuffer) target).buffer();
        device.createCommandEncoder().writeToBuffer(buffer.slice(offset, data.remaining()), data);
    }

    @Override
    public void copy(Buffer source, long sourceOffset, Buffer target, long targetOffset, long bytes) {
        device.createCommandEncoder().copyToBuffer(((GameBuffer) source).buffer().slice(sourceOffset, bytes),
                ((GameBuffer) target).buffer().slice(targetOffset, bytes));
    }

    @Override
    public OptionalLong readFreeBytes() {
        return DeviceReading.read(device).freeBytes();
    }

    @Override
    public TexelView texelView(Buffer buffer, Format format) {
        return new GameTexelView(buffer, format);
    }

    @Override
    public Texture texture(String label, Set<TextureUsage> usage, Format format, int widthTexels, int heightTexels, int mipCount) {
        GpuTexture texture = device.createTexture(label, GameTypes.textureUsage(usage), GameTypes.format(format),
                widthTexels, heightTexels, LAYER_COUNT, mipCount);
        return GameTexture.owned(texture, device.createTextureView(texture), format);
    }

    @Override
    public void write(Texture target, int mip, int x, int y, int widthTexels, int heightTexels, ByteBuffer data) {
        device.createCommandEncoder()
                .writeToTexture(((GameTexture) target).getTexture(), data, mip, BASE_LAYER, x, y, widthTexels, heightTexels);
    }

    @Override
    public void copy(Texture source, Texture target, int mip, int sourceX, int sourceY, int targetX, int targetY,
            int widthTexels, int heightTexels) {
        device.createCommandEncoder().copyTextureToTexture(((GameTexture) source).getTexture(),
                ((GameTexture) target).getTexture(), mip, targetX, targetY, sourceX, sourceY, widthTexels, heightTexels);
    }

    @Override
    public Texture getMainColor() {
        return GameTexture.borrowed(Objects.requireNonNull(
                Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(), MAIN_COLOR));
    }

    @Override
    public Texture getMainDepth() {
        return GameTexture.borrowed(Objects.requireNonNull(
                Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(), MAIN_DEPTH));
    }

    @Override
    public Texture getLightmap() {
        return GameTexture.borrowed(Minecraft.getInstance().gameRenderer.lightmap());
    }

    @Override
    public Pipeline pipeline(PipelineSpec spec) {
        GamePipeline pipeline = GamePipeline.of(spec);
        pipelines.add(pipeline);
        return pipeline;
    }

    @Override
    public Pass pass(PassSpec spec) {
        return GamePass.open(spec);
    }

    @Override
    public Staging staging(String label, int bytes, boolean isPersistentlyMapped) {
        return GameStaging.create(label, bytes, isPersistentlyMapped);
    }

    @Override
    public Readback readback(String label, int maxBytes) {
        return GameReadback.create(device, label, maxBytes);
    }

    @Override
    public Optional<Compute> getCompute() {
        return Optional.empty();
    }

    @Override
    public Optional<Foreign> getForeign() {
        return Optional.empty();
    }

    @Override
    public Optional<GameObjects> getGameObjects() {
        return Optional.empty();
    }

    @Override
    public Optional<Sparse> getSparse() {
        return Optional.empty();
    }

    @Override
    public void close() {
        GpuDeviceBackend backend = ((GpuDeviceAccessor) device).eminus$backend();
        pipelines.forEach(pipeline -> pipeline.release(backend));
        pipelines.clear();
    }
}
