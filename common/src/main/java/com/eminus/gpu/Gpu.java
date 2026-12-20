package com.eminus.gpu;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.Readback;
import com.eminus.gpu.buffer.Staging;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.compute.Compute;
import com.eminus.gpu.pass.Pass;
import com.eminus.gpu.pass.PassSpec;
import com.eminus.gpu.pipeline.Pipeline;
import com.eminus.gpu.pipeline.PipelineSpec;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;

public interface Gpu extends AutoCloseable {
    Capabilities getCapabilities();

    int getMaxTextureSideTexels(Format format);

    void assertRenderThread();

    Buffer buffer(String label, Set<BufferUsage> usage, long bytes);

    Buffer buffer(String label, Set<BufferUsage> usage, ByteBuffer data);

    void write(Buffer target, long offset, ByteBuffer data);

    void copy(Buffer source, long sourceOffset, Buffer target, long targetOffset, long bytes);

    OptionalLong readFreeBytes();

    TexelView texelView(Buffer buffer, Format format);

    Texture texture(String label, Set<TextureUsage> usage, Format format, int widthTexels, int heightTexels, int mipCount);

    void write(Texture target, int mip, int x, int y, int widthTexels, int heightTexels, ByteBuffer data);

    void copy(Texture source, Texture target, int mip, int sourceX, int sourceY, int targetX, int targetY,
            int widthTexels, int heightTexels);

    Texture getMainColor();

    Texture getMainDepth();

    Texture getLightmap();

    Pipeline pipeline(PipelineSpec spec);

    Pass pass(PassSpec spec);

    Staging staging(String label, int bytes, boolean isPersistentlyMapped);

    Readback readback(String label, int maxBytes);

    Optional<Compute> getCompute();

    Optional<Foreign> getForeign();

    Optional<GameObjects> getGameObjects();

    Optional<Sparse> getSparse();

    @Override
    void close();
}
