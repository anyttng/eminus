package com.eminus.client.model;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumSet;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.model.BakedModel;
import com.eminus.model.FaceMips;
import com.eminus.model.Mips;
import com.eminus.model.ModelMetadata;
import com.eminus.model.Solidify;
import com.eminus.model.port.MipBlend;

import org.jspecify.annotations.Nullable;

public final class ModelAtlas implements AutoCloseable {
    private static final String COLOR_LABEL = "eminus-model-atlas";
    private static final String TINT_MASK_LABEL = "eminus-model-tint-mask";
    private static final Format COLOR_FORMAT = Format.RGBA8_UNORM;
    private static final Format TINT_MASK_FORMAT = Format.R8_UNORM;
    private static final Set<TextureUsage> USAGE = EnumSet.of(TextureUsage.COPY_DST, TextureUsage.SAMPLED);
    private static final int BYTES_PER_TEXEL = 4;
    private static final int TINT_MASK_BYTES_PER_TEXEL = 1;
    private static final int STAGING_ALIGNMENT = BYTES_PER_TEXEL;
    private static final int GROWTH = 2;
    private static final int FACE_LEVELS = Mips.levelCount(BakedModel.FACE_SIDE_TEXELS);
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int RGB_MASK = 0x00FF_FFFF;

    private final Gpu gpu;
    private final int[] faceColor = new int[BakedModel.FACE_TEXELS];
    private final int[] faceTint = new int[BakedModel.FACE_TEXELS];
    private final ByteBuffer colorScratch =
            ByteBuffer.allocateDirect(BakedModel.FACE_TEXELS * BYTES_PER_TEXEL).order(ByteOrder.nativeOrder());
    private final ByteBuffer tintScratch =
            ByteBuffer.allocateDirect(BakedModel.FACE_TEXELS).order(ByteOrder.nativeOrder());

    private final int firstMip;
    private final MipBlend blend;
    private final int cellSideTexels;

    private final Texture color;
    private final Texture tintMask;
    private final int cellsPerSide;

    private ModelAtlas(Gpu gpu, int firstMip, MipBlend blend, Texture color, Texture tintMask,
            int cellsPerSide) {
        this.gpu = gpu;
        this.firstMip = firstMip;
        this.blend = blend;
        this.cellSideTexels = BakedModel.FACE_SIDE_TEXELS >> firstMip;
        this.color = color;
        this.tintMask = tintMask;
        this.cellsPerSide = cellsPerSide;
    }

    public static ModelAtlas create(Gpu gpu, int cellsPerSide, int firstMip, MipBlend blend) {
        gpu.assertRenderThread();
        if (firstMip < 0 || firstMip >= FACE_LEVELS) {
            throw new IllegalArgumentException("The model atlas cannot start from mip " + firstMip + " of a "
                    + BakedModel.FACE_SIDE_TEXELS + "-texel face.");
        }

        int cellSideTexels = BakedModel.FACE_SIDE_TEXELS >> firstMip;
        return new ModelAtlas(gpu, firstMip, blend,
                allocate(gpu, COLOR_LABEL, COLOR_FORMAT, cellsPerSide, cellSideTexels),
                allocate(gpu, TINT_MASK_LABEL, TINT_MASK_FORMAT, cellsPerSide, cellSideTexels), cellsPerSide);
    }

    public Texture getColor() {
        return color;
    }

    public Texture getTintMask() {
        return tintMask;
    }

    public int getCellsPerSide() {
        return cellsPerSide;
    }

    public int getFirstMip() {
        return firstMip;
    }

    public int getCellSideTexels() {
        return cellSideTexels;
    }

    public int meanLevel() {
        return Mips.levelCount(cellSideTexels) - 1;
    }

    public int getSideTexels() {
        return cellsPerSide * cellSideTexels;
    }

    public long bytes() {
        long bytes = 0;
        for (int level = 0; level < Mips.levelCount(cellSideTexels); level++) {
            long levelSideTexels = getSideTexels() >> level;
            bytes += levelSideTexels * levelSideTexels * (BYTES_PER_TEXEL + TINT_MASK_BYTES_PER_TEXEL);
        }

        return bytes;
    }

    public boolean canFit(int modelId) {
        return (long) (modelId + 1) * BakedModel.FACE_COUNT <= (long) cellsPerSide * cellsPerSide;
    }

    public void upload(int modelId, BakedModel model) {
        gpu.assertRenderThread();
        int slot = modelId * BakedModel.FACE_COUNT;

        for (int index = 0; index < BakedModel.FACE_COUNT; index++) {
            writeFace(model, index, slot + index);
        }
    }

    public @Nullable ModelAtlas grown(int modelCount) {
        gpu.assertRenderThread();
        int grown = cellsPerSide * GROWTH;
        int maxSideTexels = gpu.getMaxTextureSideTexels(COLOR_FORMAT);
        if (grown * cellSideTexels > maxSideTexels) {
            Eminus.LOGGER.error("The model atlas cannot grow past {} texels a side, the device limit.", maxSideTexels);
            return null;
        }

        while ((long) modelCount * BakedModel.FACE_COUNT > (long) grown * grown && grown * GROWTH * cellSideTexels <= maxSideTexels) {
            grown *= GROWTH;
        }

        return create(gpu, grown, firstMip, blend);
    }

    @Override
    public void close() {
        release();
    }

    private static Texture allocate(Gpu gpu, String label, Format format, int cellsPerSide, int cellSideTexels) {
        return gpu.texture(label, USAGE, format, cellsPerSide * cellSideTexels, cellsPerSide * cellSideTexels,
                Mips.levelCount(cellSideTexels));
    }

    private void release() {
        color.close();
        tintMask.close();
    }

    private void writeFace(BakedModel model, int index, int slot) {
        copyFace(model, index);
        boolean isOpaque = ModelMetadata.has(model.metadata(), ModelMetadata.OPAQUE);
        int[][] colorLevels = FaceMips.colorLevels(faceColor, BakedModel.FACE_SIDE_TEXELS, model.mips()[index], isOpaque,
                blend);
        int[][] tintLevels = Mips.maskChain(faceTint, BakedModel.FACE_SIDE_TEXELS);
        writeLevels(colorLevels, tintLevels, slot);
    }

    private void copyFace(BakedModel model, int index) {
        System.arraycopy(model.faces(), index * BakedModel.FACE_TEXELS, faceColor, 0, BakedModel.FACE_TEXELS);
        for (int texel = 0; texel < BakedModel.FACE_TEXELS; texel++) {
            faceTint[texel] = (faceColor[texel] & ALPHA_MASK) | (model.isTinted(index, texel) ? RGB_MASK : 0);
        }

        Solidify.apply(faceTint, BakedModel.FACE_SIDE_TEXELS, BakedModel.FACE_SIDE_TEXELS);
    }

    private void writeLevels(int[][] colorLevels, int[][] tintLevels, int slot) {
        int cellX = slot % cellsPerSide;
        int cellY = slot / cellsPerSide;
        for (int level = firstMip; level < colorLevels.length; level++) {
            int sideTexels = BakedModel.FACE_SIDE_TEXELS >> level;
            fillColor(colorLevels[level]);
            fillTint(tintLevels[level]);
            gpu.write(color, level - firstMip, cellX * sideTexels, cellY * sideTexels, sideTexels, sideTexels, colorScratch);
            gpu.write(tintMask, level - firstMip, cellX * sideTexels, cellY * sideTexels, sideTexels, sideTexels, tintScratch);
        }
    }

    private void fillColor(int[] texels) {
        colorScratch.clear();
        for (int argb : texels) {
            colorScratch.put((byte) (argb >>> 16))
                    .put((byte) (argb >>> 8))
                    .put((byte) argb)
                    .put((byte) (argb >>> 24));
        }

        colorScratch.flip();
    }

    private void fillTint(int[] texels) {
        tintScratch.clear();
        for (int argb : texels) {
            tintScratch.put((byte) (argb >>> 16));
        }

        // Vulkan stages each write in one buffer aligned to a byte: an odd tail leaves the next RGBA8 copy misaligned.
        while (tintScratch.position() % STAGING_ALIGNMENT != 0) {
            tintScratch.put((byte) 0);
        }

        tintScratch.flip();
    }
}
