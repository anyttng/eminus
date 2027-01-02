package com.eminus.render.far.client.pass;

import java.nio.ByteBuffer;
import java.util.EnumSet;
import java.util.Set;

import com.eminus.frame.client.FaceShade;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.Std140;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.handoff.NearSections;
import com.eminus.model.client.ModelAtlas;
import com.eminus.render.far.CameraOrigin;

import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

public final class FarFrame implements AutoCloseable {
    public static final Std140.Block BLOCK = Std140.block("EminusFrame");
    public static final int NO_TARGET = 0;

    private static final Std140.Member PROJ_VIEW = BLOCK.add(Std140.Type.MAT4, "EminusProjView");
    private static final Std140.Member VIEW = BLOCK.add(Std140.Type.MAT4, "EminusView");
    private static final Std140.Member MIN_BLOCK_Y = BLOCK.add(Std140.Type.INT, "EminusMinBlockY");
    private static final Std140.Member ATLAS_CELLS = BLOCK.add(Std140.Type.INT, "EminusAtlasCells");
    private static final Std140.Member ATLAS_CELL_SIDE = BLOCK.add(Std140.Type.INT, "EminusAtlasCellSide");
    private static final Std140.Member ATLAS_MEAN_LEVEL = BLOCK.add(Std140.Type.INT, "EminusAtlasMeanLevel");
    private static final Std140.Member NEAR_SIDE = BLOCK.add(Std140.Type.INT, "EminusNearSide");
    private static final Std140.Member NEAR_HEIGHT = BLOCK.add(Std140.Type.INT, "EminusNearHeight");
    private static final Std140.Member NEAR_ORIGIN = BLOCK.add(Std140.Type.IVEC3, "EminusNearOrigin");
    private static final Std140.Member SHADE_DOWN = BLOCK.add(Std140.Type.FLOAT, "EminusShadeDown");
    private static final Std140.Member SHADE_UP = BLOCK.add(Std140.Type.FLOAT, "EminusShadeUp");
    private static final Std140.Member SHADE_NORTH = BLOCK.add(Std140.Type.FLOAT, "EminusShadeNorth");
    private static final Std140.Member SHADE_SOUTH = BLOCK.add(Std140.Type.FLOAT, "EminusShadeSouth");
    private static final Std140.Member SHADE_WEST = BLOCK.add(Std140.Type.FLOAT, "EminusShadeWest");
    private static final Std140.Member SHADE_EAST = BLOCK.add(Std140.Type.FLOAT, "EminusShadeEast");
    private static final Std140.Member CAMERA_BLOCK_POS = BLOCK.add(Std140.Type.IVEC3, "EminusCameraBlockPos");
    private static final Std140.Member CAMERA_OFFSET = BLOCK.add(Std140.Type.VEC3, "EminusCameraOffset");
    private static final Std140.Member SMOOTH_LIGHTING = BLOCK.add(Std140.Type.INT, "EminusSmoothLighting");
    private static final Std140.Member RGSS = BLOCK.add(Std140.Type.INT, "EminusRgss");
    private static final Std140.Member ANISOTROPY = BLOCK.add(Std140.Type.INT, "EminusAnisotropy");
    private static final Std140.Member PIXEL_X = BLOCK.add(Std140.Type.FLOAT, "EminusPixelX");
    private static final Std140.Member PIXEL_Y = BLOCK.add(Std140.Type.FLOAT, "EminusPixelY");
    private static final Std140.Member OPAQUE_ALPHA_COMPARE = BLOCK.add(Std140.Type.INT, "EminusOpaqueAlphaCompare");
    private static final Std140.Member OPAQUE_ALPHA_REFERENCE =
            BLOCK.add(Std140.Type.FLOAT, "EminusOpaqueAlphaReference");
    private static final Std140.Member TRANSLUCENT_ALPHA_COMPARE =
            BLOCK.add(Std140.Type.INT, "EminusTranslucentAlphaCompare");
    private static final Std140.Member TRANSLUCENT_ALPHA_REFERENCE =
            BLOCK.add(Std140.Type.FLOAT, "EminusTranslucentAlphaReference");
    private static final Std140.Member UNMIPPED_ALPHA_COMPARE =
            BLOCK.add(Std140.Type.INT, "EminusUnmippedAlphaCompare");
    private static final Std140.Member UNMIPPED_ALPHA_REFERENCE =
            BLOCK.add(Std140.Type.FLOAT, "EminusUnmippedAlphaReference");
    private static final int SIZE_BYTES = BLOCK.sealSizeBytes();
    private static final float NDC_SPAN = 2.0F;

    private static final String LABEL = "eminus-far-frame";
    private static final Set<BufferUsage> USAGE = EnumSet.of(BufferUsage.UNIFORM, BufferUsage.COPY_DST);
    private static final long START_OF_BUFFER = 0L;
    private static final int ON = 1;
    private static final int OFF = 0;

    private final Gpu gpu;
    private final Buffer buffer;

    private FarFrame(Gpu gpu, Buffer buffer) {
        this.gpu = gpu;
        this.buffer = buffer;
    }

    public static FarFrame create(Gpu gpu) {
        gpu.assertRenderThread();
        return new FarFrame(gpu, gpu.buffer(LABEL, USAGE, SIZE_BYTES));
    }

    public Buffer getBuffer() {
        return buffer;
    }

    public void write(Matrix4fc viewProjection, Matrix4fc view, int minBlockY, ModelAtlas atlas, NearSections near,
            FaceShade shade, boolean hasSmoothLighting, boolean hasRgss, int anisotropy, CameraOrigin camera,
            int targetWidthPixels, int targetHeightPixels, AlphaCuts cuts) {
        gpu.assertRenderThread();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer written = BLOCK.into(stack.malloc(SIZE_BYTES))
                    .putMat4(PROJ_VIEW, viewProjection)
                    .putMat4(VIEW, view)
                    .putInt(MIN_BLOCK_Y, minBlockY)
                    .putInt(ATLAS_CELLS, atlas.getCellsPerSide())
                    .putInt(ATLAS_CELL_SIDE, atlas.getCellSideTexels())
                    .putInt(ATLAS_MEAN_LEVEL, atlas.meanLevel())
                    .putInt(NEAR_SIDE, near.getSideSections())
                    .putInt(NEAR_HEIGHT, near.getHeightSections())
                    .putIVec3(NEAR_ORIGIN, near.originBlockX(), near.originBlockY(), near.originBlockZ())
                    .putFloat(SHADE_DOWN, shade.down())
                    .putFloat(SHADE_UP, shade.up())
                    .putFloat(SHADE_NORTH, shade.north())
                    .putFloat(SHADE_SOUTH, shade.south())
                    .putFloat(SHADE_WEST, shade.west())
                    .putFloat(SHADE_EAST, shade.east())
                    .putIVec3(CAMERA_BLOCK_POS, camera.blockX(), camera.blockY(), camera.blockZ())
                    .putVec3(CAMERA_OFFSET, camera.offsetX(), camera.offsetY(), camera.offsetZ())
                    .putInt(SMOOTH_LIGHTING, hasSmoothLighting ? ON : OFF)
                    .putInt(RGSS, hasRgss ? ON : OFF)
                    .putInt(ANISOTROPY, anisotropy)
                    .putFloat(PIXEL_X, pixel(targetWidthPixels))
                    .putFloat(PIXEL_Y, pixel(targetHeightPixels))
                    .putInt(OPAQUE_ALPHA_COMPARE, cuts.opaque().getCode())
                    .putFloat(OPAQUE_ALPHA_REFERENCE, cuts.opaque().reference())
                    .putInt(TRANSLUCENT_ALPHA_COMPARE, cuts.translucent().getCode())
                    .putFloat(TRANSLUCENT_ALPHA_REFERENCE, cuts.translucent().reference())
                    .putInt(UNMIPPED_ALPHA_COMPARE, cuts.unmipped().getCode())
                    .putFloat(UNMIPPED_ALPHA_REFERENCE, cuts.unmipped().reference())
                    .get();
            gpu.write(buffer, START_OF_BUFFER, written);
        }
    }

    private static float pixel(int pixelCount) {
        return pixelCount == NO_TARGET ? 0.0F : NDC_SPAN / pixelCount;
    }

    @Override
    public void close() {
        buffer.close();
    }
}
