package com.eminus.client.model;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;

import com.eminus.client.gpu.Gpus;
import com.eminus.client.model.game.ModelSheet;
import com.eminus.client.model.game.SpriteMips;
import com.eminus.gpu.Gpu;
import com.eminus.model.BakedModel;
import com.eminus.model.BiomeColors;
import com.eminus.model.ModelBakery;
import com.eminus.model.ModelMetadata;
import com.eminus.settings.LodChoice;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class ModelReading {
    public static final String FILE_NAME = "eminus-models.png";
    public static final int MODELS = 0;
    public static final int BIOMES = 1;
    public static final int TINT_ROWS = 2;
    public static final int UPLOADED = 3;
    public static final int GROWTHS = 4;
    public static final int REUPLOADED = 5;
    public static final int CELLS_FROM = 6;
    public static final int CELLS_TO = 7;
    public static final int SIDE = 8;
    public static final int CELL_SIDE = 9;
    public static final int BYTES = 10;
    public static final int LOW_SIDE = 11;
    public static final int LOW_CELL_SIDE = 12;
    public static final int LOW_BYTES = 13;
    private static final int FIELD_COUNT = 14;

    public static final int MODEL_ID = 0;
    public static final int PRESENT = 1;
    public static final int OCCLUDING = 2;
    public static final int OCCLUDABLE = 3;
    public static final int TINTED = 4;
    public static final int INSET_UP_BITS = 5;

    private static final int BAKE_TIMEOUT_SECONDS = 60;
    private static final int NO_DETAIL = 0;
    private static final List<Block> SAMPLE = List.of(
            Blocks.STONE,
            Blocks.GRASS_BLOCK,
            Blocks.GLASS,
            Blocks.WATER,
            Blocks.OAK_LEAVES,
            Blocks.STONE_SLAB,
            Blocks.OAK_STAIRS,
            Blocks.OAK_FENCE,
            Blocks.TORCH);

    public static List<long[]> sample() {
        return run(SAMPLE.stream().map(Block::defaultBlockState).toList(), Integer.MAX_VALUE, SAMPLE.size());
    }

    public static List<long[]> upTo(int modelCount) {
        return run(everyState(), modelCount, NO_DETAIL);
    }

    private static List<long[]> run(List<BlockState> states, int modelCount, int detail) {
        Minecraft client = Minecraft.getInstance();
        ClientBakery baking = ClientBakery.start(client);
        ModelBakery bakery = baking.bakery();
        BiomeColors colors = baking.colors();

        try {
            bake(bakery, states, modelCount);
            long[] summary = new long[FIELD_COUNT];
            summary[MODELS] = bakery.getModelCount();
            summary[BIOMES] = colors.getBiomeCount();
            summary[TINT_ROWS] = colors.getRowCount();
            upload(bakery, summary);
            sheet(bakery, client.gameDirectory.toPath().resolve(FILE_NAME));

            List<long[]> rows = new ArrayList<>();
            rows.add(summary);
            rows.addAll(details(bakery, detail));
            return rows;
        } finally {
            baking.stop();
        }
    }

    static void bake(ModelBakery bakery, List<BlockState> states, int modelCount) {
        for (BlockState state : states) {
            if (bakery.getModelCount() >= modelCount) {
                return;
            }

            awaitBake(state, whenBaked -> bakery.request(state, whenBaked));
        }
    }

    static int awaitBake(BlockState state, ToIntFunction<Runnable> request) {
        CountDownLatch served = new CountDownLatch(1);
        int modelId = request.applyAsInt(served::countDown);
        if (modelId != ModelBakery.MISSING) {
            return modelId;
        }

        try {
            if (!served.await(BAKE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("The bake of " + state + " did not finish within "
                        + BAKE_TIMEOUT_SECONDS + " seconds.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while baking " + state + ".", interrupted);
        }

        return request.applyAsInt(() -> { });
    }

    private static void upload(ModelBakery bakery, long[] summary) {
        try (Gpu gpu = Gpus.create()) {
            uploadFull(gpu, bakery, summary);
            uploadLow(gpu, bakery, summary);
        }
    }

    private static void uploadFull(Gpu gpu, ModelBakery bakery, long[] summary) {
        try (ModelPublisher publisher = ModelPublisher.start(gpu, bakery,
                LodChoice.ULTRA.presetQuality().orElseThrow().atlasFirstMip(), SpriteMips::blend)) {
            summary[CELLS_FROM] = publisher.getAtlas().getCellsPerSide();
            publisher.publishAll();
            summary[UPLOADED] = publisher.getPublishedCount();
            summary[GROWTHS] = publisher.getGrowthCount();
            summary[REUPLOADED] = publisher.getReuploadCount();
            summary[CELLS_TO] = publisher.getAtlas().getCellsPerSide();
            summary[SIDE] = publisher.getAtlas().getSideTexels();
            summary[CELL_SIDE] = publisher.getAtlas().getCellSideTexels();
            summary[BYTES] = publisher.getAtlas().bytes();
        }
    }

    private static void uploadLow(Gpu gpu, ModelBakery bakery, long[] summary) {
        try (ModelPublisher publisher = ModelPublisher.start(gpu, bakery,
                LodChoice.LOW.presetQuality().orElseThrow().atlasFirstMip(), SpriteMips::blend)) {
            publisher.publishAll();
            summary[LOW_SIDE] = publisher.getAtlas().getSideTexels();
            summary[LOW_CELL_SIDE] = publisher.getAtlas().getCellSideTexels();
            summary[LOW_BYTES] = publisher.getAtlas().bytes();
        }
    }

    private static void sheet(ModelBakery bakery, Path file) {
        try {
            ModelSheet.write(models(bakery), file);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static List<BakedModel> models(ModelBakery bakery) {
        List<BakedModel> models = new ArrayList<>();
        for (int modelId = 0; modelId < bakery.getModelCount(); modelId++) {
            models.add(bakery.getModel(modelId));
        }

        return models;
    }

    private static List<long[]> details(ModelBakery bakery, int detail) {
        List<long[]> rows = new ArrayList<>();
        for (int modelId = 0; modelId < Math.min(bakery.getModelCount(), detail); modelId++) {
            BakedModel model = bakery.getModel(modelId);
            rows.add(new long[] {
                    modelId,
                    ModelMetadata.present(model.metadata()),
                    ModelMetadata.occluding(model.metadata()),
                    ModelMetadata.occludable(model.metadata()),
                    model.tintRow() != BiomeColors.NO_ROW ? 1 : 0,
                    Float.floatToIntBits(model.insets()[Direction.UP.get3DDataValue()])});
        }

        return rows;
    }

    static List<BlockState> everyState() {
        List<BlockState> states = new ArrayList<>();
        BuiltInRegistries.BLOCK.forEach(block -> states.addAll(block.getStateDefinition().getPossibleStates()));
        return states;
    }

    private ModelReading() {
    }
}
