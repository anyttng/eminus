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
import com.eminus.model.baked.ModelMetadata;

import net.minecraft.core.Direction;

public final class ModelRecords implements AutoCloseable {
    public static final int TEXELS = 9;
    public static final int PACK_ID_TEXEL = 7;
    public static final int SHADES_TEXEL = PACK_ID_TEXEL;
    public static final int UNMIPPED_TEXEL = PACK_ID_TEXEL;
    public static final int LAYER_TEXEL = PACK_ID_TEXEL;
    public static final int OVERLAP_TEXEL = 8;
    public static final int BYTES = TEXELS * 4 * Float.BYTES;
    public static final int METADATA_HALF_BITS = 16;
    static final int METADATA_LOW_FLOAT = 12;
    static final int METADATA_HIGH_FLOAT = 13;
    private static final int METADATA_HALF_MASK = (1 << METADATA_HALF_BITS) - 1;
    public static final Format TEXEL_FORMAT = Format.RGBA32_FLOAT;

    private static final String LABEL = "eminus-model-records";
    private static final Set<BufferUsage> USAGE =
            EnumSet.of(BufferUsage.TEXEL, BufferUsage.COPY_SRC, BufferUsage.COPY_DST);

    private final Gpu gpu;
    private final Buffer buffer;
    private final TexelView texels;
    private final int capacity;
    private final ByteBuffer scratch = ByteBuffer.allocateDirect(BYTES).order(ByteOrder.nativeOrder());

    private ModelRecords(Gpu gpu, Buffer buffer, int capacity) {
        this.gpu = gpu;
        this.buffer = buffer;
        this.capacity = capacity;
        texels = gpu.texelView(buffer, TEXEL_FORMAT);
    }

    public static ModelRecords create(Gpu gpu, int capacity) {
        gpu.assertRenderThread();
        return new ModelRecords(gpu, gpu.buffer(LABEL, USAGE, (long) capacity * BYTES), capacity);
    }

    public ModelRecords grown(int grownCapacity, int modelCount) {
        ModelRecords grown = create(gpu, grownCapacity);
        if (modelCount > 0) {
            gpu.copy(buffer, 0L, grown.buffer, 0L, (long) modelCount * BYTES);
        }

        return grown;
    }

    public TexelView getTexels() {
        return texels;
    }

    public int getCapacity() {
        return capacity;
    }

    public void write(int modelId, BakedModel model, int variantStart) {
        gpu.assertRenderThread();
        scratch.clear();
        encode(scratch, model, variantStart);
        scratch.flip();

        gpu.write(buffer, (long) modelId * BYTES, scratch);
    }

    static void encode(ByteBuffer scratch, BakedModel model, int variantStart) {
        float[] insets = model.insets();
        float[] bounds = model.bounds();
        int metadata = model.metadata();

        scratch.putFloat(insets[Direction.DOWN.get3DDataValue()])
                .putFloat(insets[Direction.UP.get3DDataValue()])
                .putFloat(insets[Direction.NORTH.get3DDataValue()])
                .putFloat(insets[Direction.SOUTH.get3DDataValue()])
                .putFloat(insets[Direction.WEST.get3DDataValue()])
                .putFloat(insets[Direction.EAST.get3DDataValue()])
                .putFloat(bounds[BakedModel.MIN_X])
                .putFloat(bounds[BakedModel.MIN_Y])
                .putFloat(bounds[BakedModel.MIN_Z])
                .putFloat(bounds[BakedModel.MAX_X])
                .putFloat(bounds[BakedModel.MAX_Y])
                .putFloat(bounds[BakedModel.MAX_Z])
                .putFloat(metadata & METADATA_HALF_MASK)
                .putFloat(metadata >>> METADATA_HALF_BITS)
                .putFloat(variantStart)
                .putFloat(model.variantCount());
        for (float slope : model.slopes()) {
            scratch.putFloat(slope);
        }
        scratch.putFloat(model.packId())
                .putFloat(model.shades())
                .putFloat(model.unmippedFaces())
                .putFloat(model.isLayer() ? 1.0F : 0.0F)
                .putFloat(ModelMetadata.overlapping(metadata));
        while (scratch.hasRemaining()) {
            scratch.putFloat(0.0F);
        }
    }

    @Override
    public void close() {
        texels.close();
        buffer.close();
    }
}
