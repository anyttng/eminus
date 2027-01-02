package com.eminus.model.texel;

import java.util.Arrays;

public final class Solidify {
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int RGB_MASK = 0x00FF_FFFF;
    private static final int UNREACHED = -1;

    public static void apply(int[] argb, int widthTexels, int heightTexels) {
        int texelCount = widthTexels * heightTexels;
        int[] source = new int[texelCount];
        Arrays.fill(source, UNREACHED);

        int[] queue = new int[texelCount];
        int seeded = seed(argb, widthTexels, source, queue);
        if (seeded == 0 || seeded == texelCount) {
            return;
        }

        reach(widthTexels, texelCount, source, queue, seeded);
        recolor(argb, source);
    }

    private static int seed(int[] argb, int widthTexels, int[] source, int[] queue) {
        int tail = 0;
        for (int column = 0; column < widthTexels; column++) {
            for (int index = column; index < source.length; index += widthTexels) {
                if ((argb[index] & ALPHA_MASK) != 0) {
                    source[index] = index;
                    queue[tail++] = index;
                }
            }
        }

        return tail;
    }

    private static void reach(int widthTexels, int texelCount, int[] source, int[] queue, int seeded) {
        int tail = seeded;
        for (int head = 0; head < tail; head++) {
            int index = queue[head];
            int drawn = source[index];
            int x = index % widthTexels;

            if (x < widthTexels - 1) {
                tail = spread(queue, tail, source, index + 1, drawn);
            }

            if (x > 0) {
                tail = spread(queue, tail, source, index - 1, drawn);
            }

            if (index < texelCount - widthTexels) {
                tail = spread(queue, tail, source, index + widthTexels, drawn);
            }

            if (index >= widthTexels) {
                tail = spread(queue, tail, source, index - widthTexels, drawn);
            }
        }
    }

    private static void recolor(int[] argb, int[] source) {
        for (int index = 0; index < source.length; index++) {
            if (source[index] != UNREACHED && source[index] != index) {
                argb[index] = (argb[index] & ALPHA_MASK) | (argb[source[index]] & RGB_MASK);
            }
        }
    }

    private static int spread(int[] queue, int tail, int[] source, int neighbor, int drawn) {
        if (source[neighbor] != UNREACHED) {
            return tail;
        }

        source[neighbor] = drawn;
        queue[tail] = neighbor;
        return tail + 1;
    }

    private Solidify() {
    }
}
