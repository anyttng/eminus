package com.eminus.client.gpu.opengl;

import java.nio.IntBuffer;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryStack;

record FoundArea(int viewportX, int viewportY, int viewportWidthPixels, int viewportHeightPixels, boolean isScissored,
        int scissorX, int scissorY, int scissorWidthPixels, int scissorHeightPixels) {
    private static final int RECT_INTS = 4;
    private static final int RECT_X = 0;
    private static final int RECT_Y = 1;
    private static final int RECT_WIDTH = 2;
    private static final int RECT_HEIGHT = 3;

    static FoundArea now() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer viewport = stack.mallocInt(RECT_INTS);
            IntBuffer scissor = stack.mallocInt(RECT_INTS);
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
            GL11C.glGetIntegerv(GL11C.GL_SCISSOR_BOX, scissor);
            return new FoundArea(viewport.get(RECT_X), viewport.get(RECT_Y), viewport.get(RECT_WIDTH),
                    viewport.get(RECT_HEIGHT), GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST), scissor.get(RECT_X),
                    scissor.get(RECT_Y), scissor.get(RECT_WIDTH), scissor.get(RECT_HEIGHT));
        }
    }

    void restore() {
        GameHandles.viewport(viewportX, viewportY, viewportWidthPixels, viewportHeightPixels);
        GameHandles.scissor(isScissored, scissorX, scissorY, scissorWidthPixels, scissorHeightPixels);
    }
}
