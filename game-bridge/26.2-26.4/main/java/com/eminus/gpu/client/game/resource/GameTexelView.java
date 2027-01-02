package com.eminus.gpu.client.game.resource;

import com.eminus.gpu.Format;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;

public record GameTexelView(Buffer buffer, Format format) implements TexelView {
    @Override
    public void close() {
    }
}
