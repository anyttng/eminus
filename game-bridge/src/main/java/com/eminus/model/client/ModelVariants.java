package com.eminus.model.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumSet;
import java.util.Set;

import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.model.baked.BakedModel;

public final class ModelVariants implements AutoCloseable {
    public static final int BYTES = BakedModel.VARIANT_WORDS * Integer.BYTES;
    public static final Format TEXEL_FORMAT = Format.RG32_UINT;

    private static final String LABEL = "eminus-model-variants";
    private static final Set<BufferUsage> USAGE =
            EnumSet.of(BufferUsage.TEXEL, BufferUsage.COPY_SRC, BufferUsage.COPY_DST);

    private final Gpu gpu;
    private final Buffer buffer;
    private final TexelView texels;
    private final int capacity;
    private ByteBuffer scratch = ByteBuffer.allocateDirect(BYTES).order(ByteOrder.nativeOrder());

    private ModelVariants(Gpu gpu, Buffer buffer, int capacity) {
        this.gpu = gpu;
        this.buffer = buffer;
        this.capacity = capacity;
        texels = gpu.texelView(buffer, TEXEL_FORMAT);
    }

    public static ModelVariants create(Gpu gpu, int capacity) {
        gpu.assertRenderThread();
        return new ModelVariants(gpu, gpu.buffer(LABEL, USAGE, (long) capacity * BYTES), capacity);
    }

    public ModelVariants grown(int grownCapacity, int entryCount) {
        ModelVariants grown = create(gpu, grownCapacity);
        if (entryCount > 0) {
            gpu.copy(buffer, 0L, grown.buffer, 0L, (long) entryCount * BYTES);
        }

        return grown;
    }

    public TexelView getTexels() {
        return texels;
    }

    public int getCapacity() {
        return capacity;
    }

    public void write(int start, int[] table) {
        gpu.assertRenderThread();
        int bytes = table.length * Integer.BYTES;
        if (scratch.capacity() < bytes) {
            scratch = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
        }

        scratch.clear();
        for (int word : table) {
            scratch.putInt(word);
        }

        scratch.flip();
        gpu.write(buffer, (long) start * BYTES, scratch);
    }

    @Override
    public void close() {
        texels.close();
        buffer.close();
    }
}
