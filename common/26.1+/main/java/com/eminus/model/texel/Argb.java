package com.eminus.model.texel;

import net.minecraft.util.Mth;

public final class Argb {
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int ALPHA_SHIFT = 24;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final int CHANNEL_MASK = 0xFF;
    private static final int CHANNEL_MAX = 255;
    private static final int CORNER_COUNT = 4;
    private static final int LINEAR_LEVEL_COUNT = 1024;
    private static final float LINEAR_MAX = LINEAR_LEVEL_COUNT - 1;
    private static final float SRGB_KNEE = 0.04045F;
    private static final float LINEAR_KNEE = 0.0031308F;
    private static final float LINEAR_SLOPE = 12.92F;
    private static final double GAMMA_OFFSET = 0.055;
    private static final double GAMMA_SCALE = 1.055;
    private static final double GAMMA = 2.4;
    private static final double INVERSE_GAMMA = 0.4166666666666667;

    private static final short[] SRGB_TO_LINEAR = srgbToLinear();
    private static final byte[] LINEAR_TO_SRGB = linearToSrgb();

    public static int opaque(int argb) {
        return argb | ALPHA_MASK;
    }

    public static int multiply(int first, int second) {
        if (first == -1) {
            return second;
        }

        if (second == -1) {
            return first;
        }

        return channelProduct(first, second, ALPHA_SHIFT) << ALPHA_SHIFT
                | channelProduct(first, second, RED_SHIFT) << RED_SHIFT
                | channelProduct(first, second, GREEN_SHIFT) << GREEN_SHIFT
                | channelProduct(first, second, 0);
    }

    public static int meanLinear(int first, int second, int third, int fourth) {
        int alpha = (channel(first, ALPHA_SHIFT) + channel(second, ALPHA_SHIFT) + channel(third, ALPHA_SHIFT)
                + channel(fourth, ALPHA_SHIFT)) / CORNER_COUNT;
        return alpha << ALPHA_SHIFT
                | linearMean(first, second, third, fourth, RED_SHIFT) << RED_SHIFT
                | linearMean(first, second, third, fourth, GREEN_SHIFT) << GREEN_SHIFT
                | linearMean(first, second, third, fourth, 0);
    }

    public static int darkenedAlphaBlend(int first, int second, int third, int fourth) {
        return darkenedMean(first, second, third, fourth, ALPHA_SHIFT) << ALPHA_SHIFT
                | darkenedMean(first, second, third, fourth, RED_SHIFT) << RED_SHIFT
                | darkenedMean(first, second, third, fourth, GREEN_SHIFT) << GREEN_SHIFT
                | darkenedMean(first, second, third, fourth, 0);
    }

    public static float alphaFloat(int argb) {
        return channel(argb, ALPHA_SHIFT) / (float) CHANNEL_MAX;
    }

    public static int withAlpha(float alpha, int argb) {
        return Mth.floor(alpha * CHANNEL_MAX) << ALPHA_SHIFT | (argb & ~ALPHA_MASK);
    }

    private static int darkenedMean(int first, int second, int third, int fourth, int shift) {
        float total = 0.0F;
        total += drawnLinear(first, shift);
        total += drawnLinear(second, shift);
        total += drawnLinear(third, shift);
        total += drawnLinear(fourth, shift);
        return LINEAR_TO_SRGB[Mth.floor(total / CORNER_COUNT * LINEAR_MAX)] & CHANNEL_MASK;
    }

    private static float drawnLinear(int argb, int shift) {
        return channel(argb, ALPHA_SHIFT) == 0 ? 0.0F : SRGB_TO_LINEAR[channel(argb, shift)] / LINEAR_MAX;
    }

    private static int linearMean(int first, int second, int third, int fourth, int shift) {
        int linear = (SRGB_TO_LINEAR[channel(first, shift)] + SRGB_TO_LINEAR[channel(second, shift)]
                + SRGB_TO_LINEAR[channel(third, shift)] + SRGB_TO_LINEAR[channel(fourth, shift)]) / CORNER_COUNT;
        return LINEAR_TO_SRGB[linear] & CHANNEL_MASK;
    }

    private static int channelProduct(int first, int second, int shift) {
        return channel(first, shift) * channel(second, shift) / CHANNEL_MAX;
    }

    private static int channel(int argb, int shift) {
        return argb >>> shift & CHANNEL_MASK;
    }

    private static short[] srgbToLinear() {
        short[] table = new short[CHANNEL_MAX + 1];
        for (int index = 0; index < table.length; index++) {
            float x = index / (float) CHANNEL_MAX;
            float linear = x >= SRGB_KNEE ? (float) Math.pow((x + GAMMA_OFFSET) / GAMMA_SCALE, GAMMA)
                    : x / LINEAR_SLOPE;
            table[index] = (short) Math.round(linear * LINEAR_MAX);
        }

        return table;
    }

    private static byte[] linearToSrgb() {
        byte[] table = new byte[LINEAR_LEVEL_COUNT];
        for (int index = 0; index < table.length; index++) {
            float x = index / LINEAR_MAX;
            float srgb = x >= LINEAR_KNEE ? (float) (GAMMA_SCALE * Math.pow(x, INVERSE_GAMMA) - GAMMA_OFFSET)
                    : LINEAR_SLOPE * x;
            table[index] = (byte) Math.round(srgb * CHANNEL_MAX);
        }

        return table;
    }

    private Argb() {
    }
}
