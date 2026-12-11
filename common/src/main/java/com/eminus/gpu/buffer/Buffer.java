package com.eminus.gpu.buffer;

public interface Buffer extends AutoCloseable {
    long getSizeBytes();

    @Override
    void close();
}
