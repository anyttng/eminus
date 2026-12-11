package com.eminus.store;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

import com.eminus.cell.Cell;
import com.eminus.cell.DetailLevel;

import io.airlift.compress.zstd.ZstdDecompressor;

public final class CellRecord {
    private static final int VERSION_BYTES = Byte.BYTES;
    private static final int LENGTH_BYTES = Integer.BYTES;
    private static final int HEADER_BYTES = VERSION_BYTES + LENGTH_BYTES;

    private static final int VOXELS = DetailLevel.VOXELS_PER_CELL;
    private static final int INDEX_BYTES = VOXELS * Short.BYTES;
    private static final int PALETTE_SIZE_BYTES = Integer.BYTES;
    private static final int ONE_PLANE_PALETTE = 1 << Byte.SIZE;
    private static final int ONE_PLANE = 1;
    private static final int TWO_PLANES = 2;
    private static final int MIN_PLAIN_BYTES = PALETTE_SIZE_BYTES + Long.BYTES + VOXELS;
    private static final int MAX_PLAIN_BYTES = PALETTE_SIZE_BYTES + Cell.MAX_PALETTE * Long.BYTES + INDEX_BYTES;

    private static final int DEFLATE_LEVEL = 6;
    private static final int FIRST_GUESS_SHIFT = 2;
    private static final int GROWTH = 2;
    private static final int OVERRUN_BYTES = 1;
    private static final int BYTE_MASK = 0xFF;
    private static final int INDEX_MASK = Cell.MAX_PALETTE - 1;
    private static final int DEAD = -1;
    private static final int LIVE = -2;

    private static final ThreadLocal<Deflater> DEFLATERS = ThreadLocal.withInitial(() -> new Deflater(DEFLATE_LEVEL));
    private static final ThreadLocal<Inflater> INFLATERS = ThreadLocal.withInitial(Inflater::new);

    public static byte[] encode(Cell cell) {
        return deflated(plain(cell));
    }

    private static int indexPlanes(int paletteEntryCount) {
        return paletteEntryCount <= ONE_PLANE_PALETTE ? ONE_PLANE : TWO_PLANES;
    }

    private static byte[] plain(Cell cell) {
        long[] palette = cell.copyPalette();
        short[] indices = cell.getIndices();
        int[] liveIndices = new int[palette.length];
        Arrays.fill(liveIndices, DEAD);
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            liveIndices[indices[voxel] & INDEX_MASK] = LIVE;
        }

        int liveCount = 0;
        for (int index = 0; index < palette.length; index++) {
            if (liveIndices[index] == LIVE) {
                liveIndices[index] = liveCount++;
            }
        }

        int planes = indexPlanes(liveCount);
        int highStart = PALETTE_SIZE_BYTES + liveCount * Long.BYTES;
        ByteBuffer plain = ByteBuffer.allocate(highStart + planes * VOXELS);
        plain.putInt(liveCount);
        for (int index = 0; index < palette.length; index++) {
            if (liveIndices[index] != DEAD) {
                plain.putLong(palette[index]);
            }
        }

        byte[] bytes = plain.array();
        int lowStart = highStart + (planes - ONE_PLANE) * VOXELS;
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            int index = liveIndices[indices[voxel] & INDEX_MASK];
            bytes[lowStart + voxel] = (byte) index;
            if (planes == TWO_PLANES) {
                bytes[highStart + voxel] = (byte) (index >> Byte.SIZE);
            }
        }

        return bytes;
    }

    private static byte[] deflated(byte[] plain) {
        Deflater deflater = DEFLATERS.get();
        try {
            deflater.setInput(plain);
            deflater.finish();
            byte[] record = new byte[HEADER_BYTES + (plain.length >> FIRST_GUESS_SHIFT)];
            int lengthBytes = HEADER_BYTES;
            while (!deflater.finished()) {
                if (lengthBytes == record.length) {
                    record = Arrays.copyOf(record, record.length * GROWTH);
                }

                lengthBytes += deflater.deflate(record, lengthBytes, record.length - lengthBytes);
            }

            ByteBuffer header = ByteBuffer.wrap(record);
            header.put((byte) StoreFormat.RECORD_VERSION);
            header.putInt(plain.length);
            return Arrays.copyOf(record, lengthBytes);
        } finally {
            deflater.reset();
        }
    }

    public static Cell decode(long key, byte[] record) {
        if (record.length <= HEADER_BYTES) {
            throw new DamagedRecordException("record of " + record.length + " bytes carries no body");
        }

        ByteBuffer header = ByteBuffer.wrap(record);
        int version = header.get();
        boolean isZstd = version == StoreFormat.ZSTD_RECORD_VERSION;
        if (version != StoreFormat.RECORD_VERSION && version != StoreFormat.TWO_PLANE_RECORD_VERSION && !isZstd) {
            throw new DamagedRecordException("record format version " + version + ", expected "
                    + StoreFormat.RECORD_VERSION + ", " + StoreFormat.TWO_PLANE_RECORD_VERSION + " or "
                    + StoreFormat.ZSTD_RECORD_VERSION);
        }

        int plainLengthBytes = header.getInt();
        if (plainLengthBytes < MIN_PLAIN_BYTES || plainLengthBytes > MAX_PLAIN_BYTES) {
            throw new DamagedRecordException("record claims " + plainLengthBytes + " plain bytes");
        }

        byte[] plainBytes = isZstd ? zstdDecompressed(record, plainLengthBytes) : inflated(record, plainLengthBytes);

        ByteBuffer plain = ByteBuffer.wrap(plainBytes, 0, plainLengthBytes);
        int paletteEntryCount = plain.getInt();
        int planes = version == StoreFormat.RECORD_VERSION ? indexPlanes(paletteEntryCount) : TWO_PLANES;
        if (paletteEntryCount < 1 || paletteEntryCount > Cell.MAX_PALETTE
                || plainLengthBytes != PALETTE_SIZE_BYTES + paletteEntryCount * Long.BYTES + planes * VOXELS) {
            throw new DamagedRecordException("record claims a palette of " + paletteEntryCount + " entries");
        }

        long[] palette = new long[paletteEntryCount];
        for (int entry = 0; entry < paletteEntryCount; entry++) {
            palette[entry] = plain.getLong();
        }

        short[] indices = isZstd ? interleaved(plain) : fromPlanes(plainBytes, plain.position(), planes);
        return Cell.of(key, palette, indices);
    }

    private static byte[] inflated(byte[] record, int plainLengthBytes) {
        Inflater inflater = INFLATERS.get();
        try {
            inflater.setInput(record, HEADER_BYTES, record.length - HEADER_BYTES);
            byte[] plain = new byte[plainLengthBytes + OVERRUN_BYTES];
            int filled = 0;
            while (!inflater.finished() && filled < plain.length) {
                int remainingBefore = inflater.getRemaining();
                int inflatedNow = inflater.inflate(plain, filled, plain.length - filled);
                if (inflatedNow == 0 && inflater.getRemaining() == remainingBefore) {
                    break;
                }

                filled += inflatedNow;
            }

            if (!inflater.finished() || filled != plainLengthBytes) {
                throw new DamagedRecordException("record body inflates to " + filled + " bytes"
                        + (inflater.finished() ? "" : " and more") + ", its header claims " + plainLengthBytes);
            }

            return plain;
        } catch (DataFormatException damaged) {
            throw new DamagedRecordException("record body is not Deflate data: " + damaged.getMessage());
        } finally {
            inflater.reset();
        }
    }

    private static byte[] zstdDecompressed(byte[] record, int plainLengthBytes) {
        byte[] plain = new byte[plainLengthBytes];
        new ZstdDecompressor().decompress(record, HEADER_BYTES, record.length - HEADER_BYTES, plain, 0, plainLengthBytes);
        return plain;
    }

    private static short[] fromPlanes(byte[] plain, int highStart, int planes) {
        short[] indices = new short[VOXELS];
        int lowStart = highStart + (planes - ONE_PLANE) * VOXELS;
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            indices[voxel] = (short) (plain[lowStart + voxel] & BYTE_MASK);
        }

        if (planes == TWO_PLANES) {
            for (int voxel = 0; voxel < VOXELS; voxel++) {
                indices[voxel] |= (short) ((plain[highStart + voxel] & BYTE_MASK) << Byte.SIZE);
            }
        }

        return indices;
    }

    private static short[] interleaved(ByteBuffer plain) {
        short[] indices = new short[VOXELS];
        plain.asShortBuffer().get(indices);
        return indices;
    }

    private CellRecord() {
    }
}
