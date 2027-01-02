package com.eminus.render.far.replay;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.eminus.cell.CellFrame;
import com.eminus.handoff.NearBox;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.render.arena.MeshSlot;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.OcclusionTest;
import com.eminus.render.tree.output.RenderList;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import org.joml.Matrix4f;

public record FrameScene(CellFrame frame, double eyeX, double eyeY, double eyeZ, Matrix4f farViewProjection,
        NearBox near, OcclusionTest occlusion, RenderList list, Long2ObjectOpenHashMap<MeshSlot> held,
        WrittenCommands recorded) {
    static final int MAGIC = 0x454D4652;
    static final int FORMAT_VERSION = 1;

    private static final int MATRIX_FLOATS = 16;
    private static final int[] NO_PIECES = new int[0];
    private static final MeshSlot UNLISTED = new MeshSlot(0L, 0, 0, 0, 0, new int[QuadGroups.COUNT],
            new int[QuadGroups.COUNT], new int[QuadGroups.COUNT], NO_PIECES, NO_PIECES, NO_PIECES);

    public static FrameScene read(InputStream file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file)))) {
            if (in.readInt() != MAGIC) {
                throw new IOException("The file is no frame snapshot.");
            }

            int version = in.readInt();
            if (version != FORMAT_VERSION) {
                throw new IOException("The snapshot has format " + version + ", this bench reads " + FORMAT_VERSION
                        + ": record it again.");
            }

            CellFrame frame = new CellFrame(in.readInt());
            double eyeX = in.readDouble();
            double eyeY = in.readDouble();
            double eyeZ = in.readDouble();
            Matrix4f farViewProjection = readMatrix(in);
            NearBox near = new NearBox(in.readInt(), in.readInt(), in.readInt(), in.readInt());
            OcclusionTest occlusion = readOcclusion(in);
            RenderList list = readList(in);
            Long2ObjectOpenHashMap<MeshSlot> held = readHeld(in);
            return new FrameScene(frame, eyeX, eyeY, eyeZ, farViewProjection, near, occlusion, list, held,
                    new WrittenCommands(in.readInt(), in.readInt(), in.readInt(), readInts(in, in.readInt())));
        }
    }

    private static OcclusionTest readOcclusion(DataInputStream in) throws IOException {
        DepthConvention depth = DepthConvention.of(in.readBoolean(), in.readBoolean());
        OcclusionTest test = new OcclusionTest(depth, in.readInt());
        int widthTexels = in.readInt();
        int heightTexels = in.readInt();
        int widthPixels = in.readInt();
        int heightPixels = in.readInt();
        int guardPixels = in.readInt();
        double eyeX = in.readDouble();
        double eyeY = in.readDouble();
        double eyeZ = in.readDouble();
        Matrix4f viewProjection = readMatrix(in);
        ByteBuffer texels = ByteBuffer.allocate(widthTexels * heightTexels * Float.BYTES)
                .order(ByteOrder.nativeOrder());
        while (texels.hasRemaining()) {
            texels.putFloat(in.readFloat());
        }
        test.load(texels.flip(), widthTexels, heightTexels, widthPixels, heightPixels, guardPixels, viewProjection,
                eyeX, eyeY, eyeZ, 0L);
        return test;
    }

    private static RenderList readList(DataInputStream in) throws IOException {
        int count = in.readInt();
        List<MeshSummary> meshes = new ArrayList<>(count);
        Long2IntOpenHashMap borders = new Long2IntOpenHashMap();
        for (int at = 0; at < count; at++) {
            long key = in.readLong();
            meshes.add(new MeshSummary(key, 0, in.readInt(), in.readInt(), false));
            int faces = in.readInt();
            if (faces != RenderList.NO_BORDER_FACES) {
                borders.put(key, faces);
            }
        }
        return new RenderList(List.copyOf(meshes), borders, null);
    }

    private static Long2ObjectOpenHashMap<MeshSlot> readHeld(DataInputStream in) throws IOException {
        int count = in.readInt();
        Long2ObjectOpenHashMap<MeshSlot> held = new Long2ObjectOpenHashMap<>();
        for (int at = 0; at < count; at++) {
            long key = in.readLong();
            held.put(key, in.readBoolean() ? readSlot(in, key) : UNLISTED);
        }
        return held;
    }

    private static MeshSlot readSlot(DataInputStream in, long key) throws IOException {
        return new MeshSlot(key, in.readInt(), in.readInt(), in.readInt(), in.readInt(),
                readInts(in, QuadGroups.COUNT), readInts(in, QuadGroups.COUNT), readInts(in, QuadGroups.COUNT),
                NO_PIECES, NO_PIECES, NO_PIECES);
    }

    private static int[] readInts(DataInputStream in, int count) throws IOException {
        int[] values = new int[count];
        for (int at = 0; at < count; at++) {
            values[at] = in.readInt();
        }
        return values;
    }

    private static Matrix4f readMatrix(DataInputStream in) throws IOException {
        float[] cells = new float[MATRIX_FLOATS];
        for (int at = 0; at < MATRIX_FLOATS; at++) {
            cells[at] = in.readFloat();
        }
        return new Matrix4f().set(cells);
    }
}
