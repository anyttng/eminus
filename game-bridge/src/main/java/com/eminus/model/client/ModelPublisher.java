package com.eminus.model.client;

import java.util.Arrays;

import com.eminus.Eminus;
import com.eminus.gpu.Gpu;
import com.eminus.model.ModelSource;
import com.eminus.model.baked.BakedModel;

public final class ModelPublisher implements AutoCloseable {
    public static final int START_ATLAS_CELLS_PER_SIDE = 4;
    public static final int START_RECORDS = 1024;
    public static final int START_VARIANTS = 256;

    private static final int GROWTH = 2;
    private static final long FRAME_BUDGET_NANOS = 500_000L;
    private static final long NO_BUDGET_NANOS = Long.MAX_VALUE;

    private final Gpu gpu;
    private final ModelSource bakery;
    private ModelAtlas atlas;
    private ModelRecords records;
    private ModelVariants variants;
    private int[] variantStarts = new int[START_RECORDS];
    private int publishedCount;
    private int variantEntryCount;
    private int growthCount;
    private boolean isAtlasFull;

    private ModelPublisher(Gpu gpu, ModelSource bakery, ModelAtlas atlas, ModelRecords records,
            ModelVariants variants) {
        this.gpu = gpu;
        this.bakery = bakery;
        this.atlas = atlas;
        this.records = records;
        this.variants = variants;
    }

    public static ModelPublisher start(Gpu gpu, ModelSource bakery, int atlasFirstMip) {
        gpu.assertRenderThread();
        return new ModelPublisher(gpu, bakery, ModelAtlas.create(gpu, START_ATLAS_CELLS_PER_SIDE, atlasFirstMip),
                ModelRecords.create(gpu, START_RECORDS), ModelVariants.create(gpu, START_VARIANTS));
    }

    public ModelAtlas getAtlas() {
        return atlas;
    }

    public ModelRecords getRecords() {
        return records;
    }

    public ModelVariants getVariants() {
        return variants;
    }

    public int getPublishedCount() {
        return publishedCount;
    }

    public int getCoveredModelCount() {
        return isAtlasFull ? Integer.MAX_VALUE : publishedCount;
    }

    public int getGrowthCount() {
        return growthCount;
    }

    public void publish() {
        run(FRAME_BUDGET_NANOS);
    }

    public void publishAll() {
        run(NO_BUDGET_NANOS);
    }

    private void run(long budgetNanos) {
        gpu.assertRenderThread();
        long started = System.nanoTime();
        while (tryStep()) {
            if (System.nanoTime() - started >= budgetNanos) {
                break;
            }
        }
    }

    private boolean tryStep() {
        if (isAtlasFull || publishedCount >= bakery.getModelCount()) {
            return false;
        }

        BakedModel model = bakery.getModel(publishedCount);
        if (!tryMakeRoom(model)) {
            return false;
        }

        write(model);
        publishedCount++;
        return true;
    }

    private boolean tryMakeRoom(BakedModel model) {
        int baked = bakery.getModelCount();
        if (!atlas.canFit(publishedCount) && !tryGrowAtlas(baked)) {
            return false;
        }

        if (publishedCount >= records.getCapacity()) {
            ModelRecords grown = records.grown(grownCapacity(records.getCapacity(), baked), publishedCount);
            records.close();
            records = grown;
            variantStarts = Arrays.copyOf(variantStarts, grown.getCapacity());
        }

        int wanted = variantEntryCount + model.variantCount();
        if (wanted > variants.getCapacity()) {
            ModelVariants grown = variants.grown(grownCapacity(variants.getCapacity(), wanted), variantEntryCount);
            variants.close();
            variants = grown;
        }

        return true;
    }

    private boolean tryGrowAtlas(int bakedCount) {
        ModelAtlas grown = atlas.grown(bakedCount, publishedCount);
        if (grown == null) {
            Eminus.LOGGER.error("The model atlas is full at {} models; the rest stay unpublished", publishedCount);
            isAtlasFull = true;
            return false;
        }

        atlas.close();
        atlas = grown;
        growthCount++;
        return true;
    }

    private void write(BakedModel model) {
        atlas.upload(publishedCount, bakery.takeAtlasFaces(publishedCount));
        variantStarts[publishedCount] = variantEntryCount;
        records.write(publishedCount, model, variantEntryCount);
        if (model.variantCount() > 0) {
            variants.write(variantEntryCount, model.variants());
            variantEntryCount += model.variantCount();
        }
    }

    public void retexture(int atlasFirstMip) {
        gpu.assertRenderThread();
        atlas.close();
        atlas = ModelAtlas.create(gpu, START_ATLAS_CELLS_PER_SIDE, atlasFirstMip);
        isAtlasFull = false;
        publishedCount = 0;
        variantEntryCount = 0;
        publishAll();
    }

    @Override
    public void close() {
        variants.close();
        records.close();
        atlas.close();
    }

    private static int grownCapacity(int capacity, int wanted) {
        int grown = capacity;
        while (grown < wanted) {
            grown *= GROWTH;
        }

        return grown;
    }
}
