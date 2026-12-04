package com.eminus.gpu.pass;

import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.pipeline.Pipeline;

public interface Pass extends Bindings, AutoCloseable {
    int INDEXED_INDIRECT_INTS = 5;
    int INDEXED_INDIRECT_BYTES = INDEXED_INDIRECT_INTS * Integer.BYTES;

    void pipeline(Pipeline pipeline);

    void quadIndices(int maxIndexCount);

    void draw(int vertexCount);

    void drawIndexedIndirect(Buffer commands, int firstCommand, int count);

    @Override
    void close();
}
