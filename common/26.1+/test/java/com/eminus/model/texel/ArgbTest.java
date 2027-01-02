package com.eminus.model.texel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Random;

import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.util.ARGB;

import org.junit.jupiter.api.Test;

class ArgbTest {
    private static final long SEED = 151L;
    private static final int SAMPLE_COUNT = 200_000;
    private static final int CHANNEL_VALUE_COUNT = 256;
    private static final int WHITE = -1;
    private static final int TINT = 0x8033_6699;
    private static final int CORNER_COUNT = 4;
    private static final int RGB_MASK = 0x00FF_FFFF;
    private static final String DARKENED_BLEND = "darkenedAlphaBlend";

    @Test
    void theLinearMeanMatchesTheGamesForEveryGrayAndRandomQuadruples() {
        for (int value = 0; value < CHANNEL_VALUE_COUNT; value++) {
            int gray = ARGB.color(value, value, value, value);
            int black = ARGB.color(CHANNEL_VALUE_COUNT - 1 - value, 0, 0, 0);
            assertEquals(ARGB.meanLinear(gray, black, gray, black), Argb.meanLinear(gray, black, gray, black),
                    "value " + value);
        }

        Random random = new Random(SEED);
        for (int sample = 0; sample < SAMPLE_COUNT; sample++) {
            int first = random.nextInt();
            int second = random.nextInt();
            int third = random.nextInt();
            int fourth = random.nextInt();
            assertEquals(ARGB.meanLinear(first, second, third, fourth), Argb.meanLinear(first, second, third, fourth));
        }
    }

    @Test
    void theDarkenedBlendMatchesTheGamesForRandomQuadruplesWithEmptyTexels() throws ReflectiveOperationException {
        Method game = MipmapGenerator.class.getDeclaredMethod(DARKENED_BLEND, int.class, int.class, int.class,
                int.class);
        game.setAccessible(true);
        Random random = new Random(SEED);

        for (int sample = 0; sample < SAMPLE_COUNT; sample++) {
            int[] colors = new int[CORNER_COUNT];
            for (int corner = 0; corner < CORNER_COUNT; corner++) {
                colors[corner] = random.nextBoolean() ? random.nextInt() & RGB_MASK : random.nextInt();
            }

            assertEquals(game.invoke(null, colors[0], colors[1], colors[2], colors[3]),
                    Argb.darkenedAlphaBlend(colors[0], colors[1], colors[2], colors[3]));
        }
    }

    @Test
    void multiplyAndOpaqueMatchTheGames() {
        Random random = new Random(SEED);
        for (int sample = 0; sample < SAMPLE_COUNT; sample++) {
            int first = random.nextInt();
            int second = random.nextInt();
            assertEquals(ARGB.multiply(first, second), Argb.multiply(first, second));
            assertEquals(ARGB.opaque(first), Argb.opaque(first));
        }

        assertEquals(ARGB.multiply(WHITE, TINT), Argb.multiply(WHITE, TINT));
        assertEquals(ARGB.multiply(TINT, WHITE), Argb.multiply(TINT, WHITE));
    }
}
