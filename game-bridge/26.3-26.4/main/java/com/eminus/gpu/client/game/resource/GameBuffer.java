package com.eminus.gpu.client.game.resource;

import com.eminus.gpu.buffer.Buffer;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

public record GameBuffer(GpuBuffer buffer) implements Buffer {
    @Override
    public long getSizeBytes() {
        return buffer.size();
    }

    @Override
    public void close() {
        buffer.close();
    }
}
