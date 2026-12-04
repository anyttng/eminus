package com.eminus.client.model;

import java.util.Arrays;

import com.eminus.Eminus;
import com.eminus.gpu.Gpu;
import com.eminus.model.BakedModel;
import com.eminus.model.ModelSource;
import com.eminus.model.port.MipBlend;

import org.jspecify.annotations.Nullable;

public final class ModelPublisher implements AutoCloseable {
    public static final int START_ATLAS_CELLS_PER_SIDE = 4;
    public static final int START_RECORDS = 1024;
    public static final int START_VARIANTS = 256;

    private static final int GROWTH = 2;
    private static final long FRAME_BUDGET_NANOS = 500_000L;
    private static final long NO_BUDGET_NANOS = Long.MAX_VALUE;

    private final Gpu gpu;
    private final ModelSource bakery;
    private final MipBlend blend;
    private ModelAtlas atlas;
    private ModelRecords records;
    private ModelVariants variants;
    private @Nullable ModelAtlas nextAtlas;
    private @Nullable ModelRecords nextRecords;
    private @Nullable ModelVariants nextVariants;
    private int[] variantStarts = new int[START_RECORDS];
    private int publishedCount;
    private int refilled;
    private int variantEntryCount;
    private int growthCount;
    private int reuploadCount;
    private boolean isAtlasFull;

    private ModelPublisher(Gpu gpu, ModelSource bakery, MipBlend blend, ModelAtlas atlas, ModelRecords records,
            ModelVariants variants) {
        this.gpu = gpu;
        this.bakery = bakery;
        this.blend = blend;
        this.atlas = atlas;
        this.records = records;
        this.variants = variants;
    }

    public static ModelPublisher start(Gpu gpu, ModelSource bakery, int atlasFirstMip, MipBlend blend) {
        gpu.assertRenderThread();
        return new ModelPublisher(gpu, bakery, blend,
                ModelAtlas.create(gpu, START_ATLAS_CELLS_PER_SIDE, atlasFirstMip, blend),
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

    public int getBakedCount() {
        return bakery.getModelCount();
    }

    public boolean isCovering(int modelCount) {
        return publishedCount >= modelCount || isAtlasFull;
    }

    public int getGrowthCount() {
        return growthCount;
    }

    public int getReuploadCount() {
        return reuploadCount;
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
        if (isRegrowing()) {
            if (refilled < publishedCount) {
                refill(refilled);
                refilled++;
            } else {
                swap();
            }

            return true;
        }

        if (isAtlasFull || publishedCount >= bakery.getModelCount()) {
            return false;
        }

        BakedModel model = bakery.getModel(publishedCount);
        if (tryMakeRoom(model)) {
            return !isAtlasFull;
        }

        write(model);
        publishedCount++;
        return true;
    }

    private boolean isRegrowing() {
        return nextAtlas != null || nextRecords != null || nextVariants != null;
    }

    private boolean tryMakeRoom(BakedModel model) {
        int baked = bakery.getModelCount();
        if (!atlas.canFit(publishedCount)) {
            ModelAtlas grown = atlas.grown(baked);
            if (grown == null) {
                Eminus.LOGGER.error("The model atlas is full at {} models; the rest stay unpublished", publishedCount);
                isAtlasFull = true;
                return true;
            }

            nextAtlas = grown;
        }

        if (publishedCount >= records.getCapacity()) {
            nextRecords = ModelRecords.create(gpu, grownCapacity(records.getCapacity(), baked));
        }

        int wanted = variantEntryCount + model.variantCount();
        if (wanted > variants.getCapacity()) {
            nextVariants = ModelVariants.create(gpu, grownCapacity(variants.getCapacity(), wanted));
        }

        refilled = 0;
        return isRegrowing();
    }

    private void write(BakedModel model) {
        atlas.upload(publishedCount, model);
        variantStarts[publishedCount] = variantEntryCount;
        records.write(publishedCount, model, variantEntryCount);
        if (model.variantCount() > 0) {
            variants.write(variantEntryCount, model.variants());
            variantEntryCount += model.variantCount();
        }
    }

    private void refill(int modelId) {
        BakedModel model = bakery.getModel(modelId);
        ModelAtlas grownAtlas = nextAtlas;
        if (grownAtlas != null) {
            grownAtlas.upload(modelId, model);
            reuploadCount++;
        }

        ModelRecords grownRecords = nextRecords;
        if (grownRecords != null) {
            grownRecords.write(modelId, model, variantStarts[modelId]);
        }

        ModelVariants grownVariants = nextVariants;
        if (grownVariants != null && model.variantCount() > 0) {
            grownVariants.write(variantStarts[modelId], model.variants());
        }
    }

    private void swap() {
        ModelAtlas grownAtlas = nextAtlas;
        if (grownAtlas != null) {
            atlas.close();
            atlas = grownAtlas;
            nextAtlas = null;
            growthCount++;
        }

        ModelRecords grownRecords = nextRecords;
        if (grownRecords != null) {
            records.close();
            records = grownRecords;
            nextRecords = null;
            variantStarts = Arrays.copyOf(variantStarts, grownRecords.getCapacity());
        }

        ModelVariants grownVariants = nextVariants;
        if (grownVariants != null) {
            variants.close();
            variants = grownVariants;
            nextVariants = null;
        }
    }

    public void retexture(int atlasFirstMip) {
        gpu.assertRenderThread();
        dropNext();
        atlas.close();
        atlas = ModelAtlas.create(gpu, START_ATLAS_CELLS_PER_SIDE, atlasFirstMip, blend);
        isAtlasFull = false;
        publishedCount = 0;
        variantEntryCount = 0;
        publishAll();
    }

    @Override
    public void close() {
        dropNext();
        variants.close();
        records.close();
        atlas.close();
    }

    private void dropNext() {
        ModelAtlas grownAtlas = nextAtlas;
        if (grownAtlas != null) {
            grownAtlas.close();
            nextAtlas = null;
        }

        ModelRecords grownRecords = nextRecords;
        if (grownRecords != null) {
            grownRecords.close();
            nextRecords = null;
        }

        ModelVariants grownVariants = nextVariants;
        if (grownVariants != null) {
            grownVariants.close();
            nextVariants = null;
        }
    }

    private static int grownCapacity(int capacity, int wanted) {
        int grown = capacity;
        while (grown < wanted) {
            grown *= GROWTH;
        }

        return grown;
    }
}
