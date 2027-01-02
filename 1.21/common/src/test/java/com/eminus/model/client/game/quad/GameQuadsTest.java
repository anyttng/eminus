package com.eminus.model.client.game.quad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.eminus.VanillaBootstrap;
import com.eminus.model.client.game.sprite.GameSprite;
import com.eminus.model.port.ModelQuad;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GameQuadsTest {
    private static final int VERTEX_INTS = 8;
    private static final int UV_INT = 4;
    private static final int TINT_LAYER = 2;
    private static final int SIDE_COUNT = 7;
    private static final long SEED = 42L;
    private static final float[][] CORNERS = {{0.0F, 0.0F, 0.0F}, {1.0F, 0.0F, 0.0F}, {1.0F, 1.0F, 0.0F},
            {0.0F, 1.0F, 0.0F}};
    private static final float[] UVS = {0.125F, 0.25F, 0.375F, 0.5F, 0.625F, 0.75F, 0.875F, 1.0F};

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    @Test
    void aQuadKeepsItsCornersUvsTintTranslucencyAndFace() {
        BakedQuad game = quad(Direction.EAST, TINT_LAYER);

        ModelQuad quad = GameQuads.of(new LayeredQuad(game, true, true, true));

        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            float[] position = CORNERS[corner];
            assertEquals(new Vector3f(position[0], position[1], position[2]), quad.getCorner(corner), "corner " + corner);
            assertEquals(UVS[corner * 2], quad.getU(corner), "u " + corner);
            assertEquals(UVS[corner * 2 + 1], quad.getV(corner), "v " + corner);
        }

        assertEquals(TINT_LAYER, quad.tintLayer());
        assertTrue(quad.isTinted());
        assertTrue(quad.isTranslucent());
        assertEquals(0, quad.emission());
        assertSame(Direction.EAST, quad.face());
        assertEquals(new GameSprite(null, true), quad.sprite());
    }

    @Test
    void anUntintedQuadOutsideTheTranslucentLayerReadsAsNeither() {
        ModelQuad quad = GameQuads.of(new LayeredQuad(quad(Direction.UP, ModelQuad.NO_TINT), false, true, true));

        assertEquals(ModelQuad.NO_TINT, quad.tintLayer());
        assertFalse(quad.isTinted());
        assertFalse(quad.isTranslucent());
    }

    @Test
    void theUnculledQuadsComeBeforeTheFaceQuads() {
        BakedQuad unculled = quad(Direction.UP, ModelQuad.NO_TINT);
        BakedQuad north = quad(Direction.NORTH, ModelQuad.NO_TINT);
        List<LayeredQuad> into = new ArrayList<>();

        GameQuads.gather(new ReplayRandom(RandomSource.create(SEED)), RenderType.solid(), true, (side, random) -> {
            if (side == null) {
                return List.of(unculled);
            }

            return side == Direction.NORTH ? List.of(north) : List.of();
        }, into);

        assertEquals(List.of(new LayeredQuad(unculled, false, true, true), new LayeredQuad(north, false, true, true)),
                into);
    }

    @Test
    void aQuadOfTheCutoutLayerIsUnmippedAndOneOfTheTranslucentLayerIsTranslucent() {
        BakedQuad game = quad(Direction.UP, ModelQuad.NO_TINT);
        List<LayeredQuad> into = new ArrayList<>();

        for (RenderType layer : List.of(RenderType.cutout(), RenderType.cutoutMipped(), RenderType.translucent())) {
            GameQuads.gather(new ReplayRandom(RandomSource.create(SEED)), layer, true,
                    (side, random) -> side == null ? List.of(game) : List.of(), into);
        }

        assertEquals(List.of(new LayeredQuad(game, false, false, true), new LayeredQuad(game, false, true, true),
                new LayeredQuad(game, true, true, true)), into);
    }

    @Test
    void everySideDrawsFromTheSeedTheCallerSet() {
        List<Long> draws = new ArrayList<>();

        GameQuads.gather(new ReplayRandom(RandomSource.create(SEED)), RenderType.solid(), true, (side, random) -> {
            draws.add(random.nextLong());
            return List.of();
        }, new ArrayList<>());

        long expected = RandomSource.create(SEED).nextLong();
        assertEquals(SIDE_COUNT, draws.size());
        for (long draw : draws) {
            assertEquals(expected, draw);
        }
    }

    private static BakedQuad quad(Direction face, int tintLayer) {
        int[] vertices = new int[ModelQuad.CORNER_COUNT * VERTEX_INTS];
        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            int base = corner * VERTEX_INTS;
            for (int axis = 0; axis < CORNERS[corner].length; axis++) {
                vertices[base + axis] = Float.floatToRawIntBits(CORNERS[corner][axis]);
            }

            vertices[base + UV_INT] = Float.floatToRawIntBits(UVS[corner * 2]);
            vertices[base + UV_INT + 1] = Float.floatToRawIntBits(UVS[corner * 2 + 1]);
        }

        return new BakedQuad(vertices, tintLayer, face, null, true);
    }
}
