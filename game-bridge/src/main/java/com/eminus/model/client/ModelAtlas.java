package com.eminus.model.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.EnumSet;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;
import com.eminus.model.baked.AtlasFaces;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.texel.Mips;

import org.jspecify.annotations.Nullable;

public final class ModelAtlas implements AutoCloseable {
    private static final String COLOR_LABEL = "eminus-model-atlas";
    private static final String TINT_MASK_LABEL = "eminus-model-tint-mask";
    private static final Format COLOR_FORMAT = Format.RGBA8_UNORM;
    private static final Format TINT_MASK_FORMAT = Format.R8_UNORM;
    private static final Set<TextureUsage> USAGE =
            EnumSet.of(TextureUsage.COPY_SRC, TextureUsage.COPY_DST, TextureUsage.SAMPLED);
    private static final int BYTES_PER_TEXEL = 4;
    private static final int TINT_MASK_BYTES_PER_TEXEL = 1;
    private static final int STAGING_ALIGNMENT = BYTES_PER_TEXEL;
    private static final int GROWTH = 2;
    private static final int FACE_LEVELS = Mips.levelCount(BakedModel.FACE_SIDE_TEXELS);
    private static final int MODEL_TEXELS = BakedModel.FACE_COUNT * BakedModel.FACE_TEXELS;

    private final Gpu gpu;
    private final ByteBuffer colorScratch =
            ByteBuffer.allocateDirect(MODEL_TEXELS * BYTES_PER_TEXEL).order(ByteOrder.nativeOrder());
    private final ByteBuffer tintScratch =
            ByteBuffer.allocateDirect(MODEL_TEXELS + STAGING_ALIGNMENT).order(ByteOrder.nativeOrder());

    private final int firstMip;
    private final int cellSideTexels;

    private final Texture color;
    private final Texture tintMask;
    private final int cellsPerSide;

    private ModelAtlas(Gpu gpu, int firstMip, Texture color, Texture tintMask, int cellsPerSide) {
        this.gpu = gpu;
        this.firstMip = firstMip;
        this.cellSideTexels = BakedModel.FACE_SIDE_TEXELS >> firstMip;
        this.color = color;
        this.tintMask = tintMask;
        this.cellsPerSide = cellsPerSide;
    }

    public static ModelAtlas create(Gpu gpu, int cellsPerSide, int firstMip) {
        gpu.assertRenderThread();
        if (firstMip < 0 || firstMip >= FACE_LEVELS) {
            throw new IllegalArgumentException("The model atlas cannot start from mip " + firstMip + " of a "
                    + BakedModel.FACE_SIDE_TEXELS + "-texel face.");
        }

        int cellSideTexels = BakedModel.FACE_SIDE_TEXELS >> firstMip;
        return new ModelAtlas(gpu, firstMip, allocate(gpu, COLOR_LABEL, COLOR_FORMAT, cellsPerSide, cellSideTexels),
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

    public void upload(int modelId, AtlasFaces faces) {
        gpu.assertRenderThread();
        int slot = modelId * BakedModel.FACE_COUNT;
        int face = 0;
        while (face < BakedModel.FACE_COUNT) {
            int faceCount = Math.min(BakedModel.FACE_COUNT - face, cellsPerSide - (slot + face) % cellsPerSide);
            writeRun(faces, face, faceCount, slot + face);
            face += faceCount;
        }
    }

    public @Nullable ModelAtlas grown(int modelCount, int publishedCount) {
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

        ModelAtlas larger = create(gpu, grown, firstMip);
        larger.copyRows(this, publishedCount);
        return larger;
    }

    private void copyRows(ModelAtlas smaller, int modelCount) {
        int rowCells = smaller.cellsPerSide;
        int factor = cellsPerSide / rowCells;
        int rowCount = Math.ceilDiv(modelCount * BakedModel.FACE_COUNT, rowCells);
        for (int mip = 0; mip < Mips.levelCount(cellSideTexels); mip++) {
            int mipCellTexels = cellSideTexels >> mip;
            for (int row = 0; row < rowCount; row++) {
                int targetX = row % factor * rowCells * mipCellTexels;
                int targetY = row / factor * mipCellTexels;
                int sourceY = row * mipCellTexels;
                gpu.copy(smaller.color, color, mip, 0, sourceY, targetX, targetY, rowCells * mipCellTexels,
                        mipCellTexels);
                gpu.copy(smaller.tintMask, tintMask, mip, 0, sourceY, targetX, targetY, rowCells * mipCellTexels,
                        mipCellTexels);
            }
        }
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

    private void writeRun(AtlasFaces faces, int firstFace, int faceCount, int slot) {
        int cellX = slot % cellsPerSide;
        int cellY = slot / cellsPerSide;
        for (int level = firstMip; level < faces.getLevelCount(); level++) {
            int sideTexels = BakedModel.FACE_SIDE_TEXELS >> level;
            fillColor(faces.colorLevels(), firstFace, faceCount, level, sideTexels);
            fillTint(faces.tintLevels(), firstFace, faceCount, level, sideTexels);
            gpu.write(color, level - firstMip, cellX * sideTexels, cellY * sideTexels, faceCount * sideTexels, sideTexels,
                    colorScratch);
            gpu.write(tintMask, level - firstMip, cellX * sideTexels, cellY * sideTexels, faceCount * sideTexels,
                    sideTexels, tintScratch);
        }
    }

    private void fillColor(int[][][] levels, int firstFace, int faceCount, int level, int sideTexels) {
        colorScratch.clear();
        for (int row = 0; row < sideTexels; row++) {
            for (int face = firstFace; face < firstFace + faceCount; face++) {
                putColorRow(levels[face][level], row * sideTexels, sideTexels);
            }
        }

        colorScratch.flip();
    }

    private void putColorRow(int[] texels, int start, int length) {
        for (int texel = start; texel < start + length; texel++) {
            int argb = texels[texel];
            colorScratch.put((byte) (argb >>> 16))
                    .put((byte) (argb >>> 8))
                    .put((byte) argb)
                    .put((byte) (argb >>> 24));
        }
    }

    private void fillTint(int[][][] levels, int firstFace, int faceCount, int level, int sideTexels) {
        tintScratch.clear();
        for (int row = 0; row < sideTexels; row++) {
            for (int face = firstFace; face < firstFace + faceCount; face++) {
                putTintRow(levels[face][level], row * sideTexels, sideTexels);
            }
        }

        // Vulkan stages each write in one buffer aligned to a byte: an odd tail leaves the next RGBA8 copy misaligned.
        while (tintScratch.position() % STAGING_ALIGNMENT != 0) {
            tintScratch.put((byte) 0);
        }

        tintScratch.flip();
    }

    private void putTintRow(int[] texels, int start, int length) {
        for (int texel = start; texel < start + length; texel++) {
            tintScratch.put((byte) (texels[texel] >>> 16));
        }
    }
}
