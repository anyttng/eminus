package com.eminus.store;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.Deflater;

import com.eminus.cell.Cell;
import com.eminus.cell.DetailLevel;

import io.airlift.compress.zstd.ZstdCompressor;

final class LegacyRecords {
    private static final int HEADER_BYTES = Byte.BYTES + Integer.BYTES;

    static byte[] zstd(Cell cell) {
        long[] palette = cell.copyPalette();
        ByteBuffer plain = ByteBuffer.allocate(Integer.BYTES + palette.length * Long.BYTES
                + DetailLevel.VOXELS_PER_CELL * Short.BYTES);
        plain.putInt(palette.length);
        for (long entry : palette) {
            plain.putLong(entry);
        }

        plain.asShortBuffer().put(cell.getIndices());
        byte[] plainBytes = plain.array();

        ZstdCompressor compressor = new ZstdCompressor();
        byte[] record = new byte[HEADER_BYTES + compressor.maxCompressedLength(plainBytes.length)];
        int packed = compressor.compress(plainBytes, 0, plainBytes.length, record, HEADER_BYTES,
                record.length - HEADER_BYTES);
        ByteBuffer header = ByteBuffer.wrap(record);
        header.put((byte) StoreFormat.ZSTD_RECORD_VERSION);
        header.putInt(plainBytes.length);
        return Arrays.copyOf(record, HEADER_BYTES + packed);
    }

    static byte[] twoPlanes(Cell cell) {
        long[] palette = cell.copyPalette();
        short[] indices = cell.getIndices();
        int voxels = DetailLevel.VOXELS_PER_CELL;
        ByteBuffer plain = ByteBuffer.allocate(Integer.BYTES + palette.length * Long.BYTES + voxels * Short.BYTES);
        plain.putInt(palette.length);
        for (long entry : palette) {
            plain.putLong(entry);
        }

        byte[] plainBytes = plain.array();
        int highStart = plain.position();
        for (int voxel = 0; voxel < voxels; voxel++) {
            plainBytes[highStart + voxel] = (byte) (indices[voxel] >> Byte.SIZE);
            plainBytes[highStart + voxels + voxel] = (byte) indices[voxel];
        }

        Deflater deflater = new Deflater();
        deflater.setInput(plainBytes);
        deflater.finish();
        byte[] body = new byte[plainBytes.length + plainBytes.length];
        int packed = deflater.deflate(body);
        deflater.end();

        ByteBuffer record = ByteBuffer.allocate(HEADER_BYTES + packed);
        record.put((byte) StoreFormat.TWO_PLANE_RECORD_VERSION);
        record.putInt(plainBytes.length);
        record.put(body, 0, packed);
        return record.array();
    }

    private LegacyRecords() {
    }
}
