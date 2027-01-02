package com.eminus.model.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.eminus.model.ModelBakery;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.FaceMips;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.client.game.GameModels;
import com.eminus.model.client.game.sprite.SpriteMips;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.Sprite;
import com.eminus.model.texel.Mips;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

public final class MipReading {
    public static final int STATE_ID = 0;
    public static final int SEE_THROUGH_LEAVES = 1;
    public static final int FACE = 2;
    public static final int STRATEGY = 3;
    public static final int OPAQUE = 4;
    public static final int WHOLE_SPRITE = 5;
    public static final int SYMMETRY = 6;
    public static final int LEVELS = 7;
    public static final int FIRST_OFF = 8;
    public static final int OFF_LEVEL = FIRST_OFF + Mips.levelCount(BakedModel.FACE_SIDE_TEXELS);
    public static final int OFF_TEXEL = OFF_LEVEL + 1;
    public static final int OFF_OURS = OFF_TEXEL + 1;
    public static final int OFF_GAME = OFF_OURS + 1;
    public static final int NOT_COMPARED = -1;
    private static final int FIELD_COUNT = OFF_GAME + 1;

    private static final String THREAD_NAME = "eminus-mip-reading";
    private static final int ALPHA_MASK = 0xFF00_0000;
    private static final int SYMMETRY_COUNT = 8;
    private static final int FLIP_X = 1;
    private static final int FLIP_Y = 2;
    private static final int TRANSPOSE = 4;
    private static final float UV_EPSILON = 1.0E-5F;
    private static final boolean[] LEAF_MODES = {true, false};
    private static final Direction[] FACES = Direction.values();

    public static CompletableFuture<List<long[]>> start() {
        Minecraft client = Minecraft.getInstance();
        CompletableFuture<List<long[]>> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                List<long[]> rows = new ArrayList<>();
                for (boolean areLeavesSeeThrough : LEAF_MODES) {
                    rows.addAll(run(client, areLeavesSeeThrough));
                }

                result.complete(rows);
            } catch (RuntimeException failure) {
                result.completeExceptionally(failure);
            }
        }, THREAD_NAME);
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private static List<long[]> run(Minecraft client, boolean areLeavesSeeThrough) {
        ClientBakery baking = ClientBakery.start(client, areLeavesSeeThrough);
        GameModels game = GameModels.of(client, areLeavesSeeThrough);
        List<long[]> rows = new ArrayList<>();

        try {
            List<BlockState> states = sample();
            ModelBakery bakery = baking.bakery();
            ModelReading.bake(bakery, states, Integer.MAX_VALUE);

            for (BlockState state : states) {
                BakedModel model = bakery.getModel(bakery.modelId(state));
                List<ModelQuad> quads = new ArrayList<>();
                game.blocks().getModel(state).quads(RandomSource.create(state.getSeed(BlockPos.ZERO)), quads);

                for (Direction face : FACES) {
                    rows.add(row(state, face, model, quads, areLeavesSeeThrough));
                }
            }
        } finally {
            baking.stop();
        }

        return rows;
    }

    private static List<BlockState> sample() {
        List<BlockState> states = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof LeavesBlock) {
                states.add(block.defaultBlockState());
            }
        }

        states.add(Blocks.STONE.defaultBlockState());
        return states;
    }

    private static long[] row(BlockState state, Direction face, BakedModel model, List<ModelQuad> quads,
            boolean areLeavesSeeThrough) {
        int index = face.get3DDataValue();
        boolean isOpaque = ModelMetadata.has(model.metadata(), ModelMetadata.OPAQUE);
        long[] row = header(state, index, model, isOpaque, areLeavesSeeThrough);
        ModelQuad quad = wholeSpriteQuad(quads, face);
        if (quad == null) {
            return row;
        }

        int[][] gameLevels = SpriteMips.levels(quad.sprite());
        if (gameLevels[0].length != BakedModel.FACE_TEXELS) {
            return row;
        }

        row[WHOLE_SPRITE] = 1;
        compare(row, ourLevels(model, index, isOpaque), gameLevels, isOpaque);
        return row;
    }

    @SuppressWarnings("EnumOrdinal")
    private static long[] header(BlockState state, int index, BakedModel model, boolean isOpaque,
            boolean areLeavesSeeThrough) {
        long[] row = new long[FIELD_COUNT];
        Arrays.fill(row, FIRST_OFF, OFF_LEVEL, NOT_COMPARED);
        row[STATE_ID] = Block.getId(state);
        row[SEE_THROUGH_LEAVES] = areLeavesSeeThrough ? 1 : 0;
        row[FACE] = index;
        row[STRATEGY] = model.mips()[index].strategy().ordinal();
        row[OPAQUE] = isOpaque ? 1 : 0;
        row[SYMMETRY] = NOT_COMPARED;
        row[OFF_LEVEL] = NOT_COMPARED;
        return row;
    }

    private static int[][] ourLevels(BakedModel model, int index, boolean isOpaque) {
        int[] face0 = new int[BakedModel.FACE_TEXELS];
        System.arraycopy(model.faces(), index * BakedModel.FACE_TEXELS, face0, 0, BakedModel.FACE_TEXELS);
        return FaceMips.colorLevels(face0, BakedModel.FACE_SIDE_TEXELS, model.mips()[index], isOpaque, SpriteMips::blend);
    }

    private static void compare(long[] row, int[][] ours, int[][] gameLevels, boolean isOpaque) {
        int levelCount = Math.min(ours.length, gameLevels.length);
        row[LEVELS] = levelCount;
        int symmetry = symmetry(ours[0], gameLevels[0], isOpaque);
        row[SYMMETRY] = symmetry;
        for (int level = 0; level < levelCount; level++) {
            row[FIRST_OFF + level] = mismatchCount(ours[level], gameLevels[level], BakedModel.FACE_SIDE_TEXELS >> level,
                    symmetry, isOpaque, row[OFF_LEVEL] == NOT_COMPARED ? row : null, level);
        }
    }

    private static int symmetry(int[] ours, int[] game, boolean isOpaque) {
        int symmetry = 0;
        int fewest = Integer.MAX_VALUE;
        for (int candidate = 0; candidate < SYMMETRY_COUNT; candidate++) {
            int off = mismatchCount(ours, game, BakedModel.FACE_SIDE_TEXELS, candidate, isOpaque, null, 0);
            if (off < fewest) {
                fewest = off;
                symmetry = candidate;
            }
        }

        return symmetry;
    }

    private static @Nullable ModelQuad wholeSpriteQuad(List<ModelQuad> quads, Direction face) {
        ModelQuad found = null;
        for (ModelQuad quad : quads) {
            if (quad.face() != face) {
                continue;
            }

            if (found != null) {
                return null;
            }

            found = quad;
        }

        return found != null && isCoveringSprite(found) ? found : null;
    }

    private static boolean isCoveringSprite(ModelQuad quad) {
        Sprite sprite = quad.sprite();
        float minU = Float.MAX_VALUE;
        float maxU = -Float.MAX_VALUE;
        float minV = Float.MAX_VALUE;
        float maxV = -Float.MAX_VALUE;
        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            minU = Math.min(minU, quad.getU(corner));
            maxU = Math.max(maxU, quad.getU(corner));
            minV = Math.min(minV, quad.getV(corner));
            maxV = Math.max(maxV, quad.getV(corner));
        }

        return Math.abs(minU - sprite.getU0()) <= UV_EPSILON && Math.abs(maxU - sprite.getU1()) <= UV_EPSILON
                && Math.abs(minV - sprite.getV0()) <= UV_EPSILON && Math.abs(maxV - sprite.getV1()) <= UV_EPSILON;
    }

    private static int mismatchCount(int[] ours, int[] game, int sideTexels, int symmetry, boolean isOpaque,
            long @Nullable [] firstOff, int level) {
        int off = 0;
        for (int y = 0; y < sideTexels; y++) {
            for (int x = 0; x < sideTexels; x++) {
                int texel = y * sideTexels + x;
                int mine = ours[mapped(x, y, sideTexels, symmetry)];
                int theirs = isOpaque ? game[texel] | ALPHA_MASK : game[texel];
                if (mine == theirs) {
                    continue;
                }

                if (off == 0 && firstOff != null) {
                    firstOff[OFF_LEVEL] = level;
                    firstOff[OFF_TEXEL] = texel;
                    firstOff[OFF_OURS] = Integer.toUnsignedLong(mine);
                    firstOff[OFF_GAME] = Integer.toUnsignedLong(game[texel]);
                }

                off++;
            }
        }

        return off;
    }

    private static int mapped(int x, int y, int sideTexels, int symmetry) {
        int u = (symmetry & TRANSPOSE) != 0 ? y : x;
        int v = (symmetry & TRANSPOSE) != 0 ? x : y;
        u = (symmetry & FLIP_X) != 0 ? sideTexels - 1 - u : u;
        v = (symmetry & FLIP_Y) != 0 ? sideTexels - 1 - v : v;
        return v * sideTexels + u;
    }

    private MipReading() {
    }
}
