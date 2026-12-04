package com.eminus.gpu.buffer;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

import com.eminus.gpu.Format;
import com.eminus.gpu.texture.Texture;

public interface Readback extends AutoCloseable {
    int SLOT_COUNT = 3;
    long REFUSED = -1L;

    long request(Texture source, int mip, int x, int y, int widthTexels, int heightTexels);

    boolean tryPoll(Consumer<Read> reader);

    @Override
    void close();

    record Read(long sequence, int widthTexels, int heightTexels, Format format, ByteBuffer texels) {
    }
}
