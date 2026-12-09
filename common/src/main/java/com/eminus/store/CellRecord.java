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
    private static final int MIN_PLAIN_BYTES = PALETTE_SIZE_BYTES + Long.BYTES + INDEX_BYTES;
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

        int highStart = PALETTE_SIZE_BYTES + liveCount * Long.BYTES;
        ByteBuffer plain = ByteBuffer.allocate(highStart + INDEX_BYTES);
        plain.putInt(liveCount);
        for (int index = 0; index < palette.length; index++) {
            if (liveIndices[index] != DEAD) {
                plain.putLong(palette[index]);
            }
        }

        byte[] bytes = plain.array();
        int lowStart = highStart + VOXELS;
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            int index = liveIndices[indices[voxel] & INDEX_MASK];
            bytes[highStart + voxel] = (byte) (index >> Byte.SIZE);
            bytes[lowStart + voxel] = (byte) index;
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
        if (version != StoreFormat.RECORD_VERSION && version != StoreFormat.ZSTD_RECORD_VERSION) {
            throw new DamagedRecordException("record format version " + version + ", expected "
                    + StoreFormat.RECORD_VERSION + " or " + StoreFormat.ZSTD_RECORD_VERSION);
        }

        int plainLengthBytes = header.getInt();
        if (plainLengthBytes < MIN_PLAIN_BYTES || plainLengthBytes > MAX_PLAIN_BYTES) {
            throw new DamagedRecordException("record claims " + plainLengthBytes + " plain bytes");
        }

        boolean hasPlanes = version == StoreFormat.RECORD_VERSION;
        byte[] plainBytes = hasPlanes ? inflated(record, plainLengthBytes) : zstdDecompressed(record, plainLengthBytes);

        ByteBuffer plain = ByteBuffer.wrap(plainBytes, 0, plainLengthBytes);
        int paletteEntryCount = plain.getInt();
        if (paletteEntryCount < 1 || paletteEntryCount > Cell.MAX_PALETTE
                || plainLengthBytes != PALETTE_SIZE_BYTES + paletteEntryCount * Long.BYTES + INDEX_BYTES) {
            throw new DamagedRecordException("record claims a palette of " + paletteEntryCount + " entries");
        }

        long[] palette = new long[paletteEntryCount];
        for (int entry = 0; entry < paletteEntryCount; entry++) {
            palette[entry] = plain.getLong();
        }

        short[] indices = hasPlanes ? fromPlanes(plainBytes, plain.position()) : interleaved(plain);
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

    private static short[] fromPlanes(byte[] plain, int highStart) {
        short[] indices = new short[VOXELS];
        int lowStart = highStart + VOXELS;
        for (int voxel = 0; voxel < VOXELS; voxel++) {
            indices[voxel] = (short) ((plain[highStart + voxel] & BYTE_MASK) << Byte.SIZE
                    | (plain[lowStart + voxel] & BYTE_MASK));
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
