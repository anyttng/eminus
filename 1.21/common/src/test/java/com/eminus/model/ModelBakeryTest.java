package com.eminus.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.FaceMask;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.BakedState;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.baked.WeightedModel;
import com.eminus.model.rig.TestBakery;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

import it.unimi.dsi.fastutil.ints.IntSet;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ModelBakeryTest {
    private static final int WHITE = 0xFFFF_FFFF;
    private static final int BLUE = 0xFF00_00FF;
    private static final int GREEN = 0xFF00_FF00;
    private static final int CLEAR_GREEN = 0x0000_FF00;
    private static final int BOTH_MODELS = 2;
    private static final int SECONDS = 5;
    private static final int RACED_STATE_COUNT = 2000;
    private static final int LIGHT_WEIGHT = 1;
    private static final int HEAVY_WEIGHT = 3;
    private static final int STONE_PACK_ID = 10_001;
    private static final int DIRT_PACK_ID = 10_002;
    private static final int SLAB_PACK_ID = 10_010;
    private static final int WATER_PACK_ID = 10_020;
    private static final int[] PART_COLORS = {0xFF11_1111, 0xFF22_2222, 0xFF33_3333, 0xFF44_4444};
    private static final int[][] POSITIONS = {{0, 70, 0}, {-17, 64, 31}, {1025, 12, -4000}, {-30_000, 200, 9}};

    private static BlockState stone;
    private static BlockState dirt;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
        stone = Blocks.STONE.defaultBlockState();
        dirt = Blocks.DIRT.defaultBlockState();
    }

    @Test
    void twoStatesThatBakeToTheSameResultShareOneModelId() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            assertEquals(bakery.modelId(stone), bakery.modelId(dirt));
            assertEquals(1, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void twoStatesWithOneMainModelAndDifferentPiecesTakeTwoIdsEachWithItsOwnPieces() throws InterruptedException {
        BakedModel main = BakedModel.solid(WHITE);
        BakedModel blue = BakedModel.solid(BLUE);
        ModelBakery bakery = TestBakery.start(state -> new BakedState(state.equals(stone)
                ? main.withPieces(List.of(blue))
                : main.withPieces(List.of(blue, BakedModel.solid(GREEN))), null));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);
            int[] stonePieces = bakery.pieceIds(bakery.modelId(stone));
            int[] dirtPieces = bakery.pieceIds(bakery.modelId(dirt));

            assertNotEquals(bakery.modelId(stone), bakery.modelId(dirt));
            assertEquals(1, stonePieces.length);
            assertEquals(BOTH_MODELS, dirtPieces.length);
            assertEquals(stonePieces[0], dirtPieces[0]);
            assertEquals(GREEN, bakery.getModel(dirtPieces[1]).argb(0, 0));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aRequestForAnUnbakedStateIsAnsweredOnceItIsServed() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null));

        try {
            CountDownLatch served = new CountDownLatch(1);

            assertEquals(ModelBakery.MISSING, bakery.request(stone, served::countDown));
            assertTrue(served.await(SECONDS, TimeUnit.SECONDS));
            assertNotEquals(ModelBakery.MISSING, bakery.modelId(stone));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void everyRequesterOfOneStateIsAnsweredByTheSingleBake() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        ModelBakery bakery = TestBakery.start(state -> {
            await(release);
            return new BakedState(BakedModel.solid(WHITE), null);
        });

        try {
            CountDownLatch served = new CountDownLatch(2);

            assertEquals(ModelBakery.MISSING, bakery.request(stone, served::countDown));
            assertEquals(ModelBakery.MISSING, bakery.request(stone, served::countDown));
            release.countDown();

            assertTrue(served.await(SECONDS, TimeUnit.SECONDS));
            assertEquals(1, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    @SuppressWarnings("ReferenceEquality")
    void aThrowingBakeYieldsThePlaceholderAndLeavesTheThreadServing() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> {
            if (state == stone) {
                throw new IllegalStateException("no model for " + state);
            }

            return new BakedState(BakedModel.solid(WHITE), null);
        });

        try {
            awaitBake(bakery, stone);
            assertEquals(BakedModel.solid(ModelBakery.PLACEHOLDER_COLOR), bakery.getModel(bakery.modelId(stone)));

            awaitBake(bakery, dirt);
            assertEquals(BakedModel.solid(WHITE), bakery.getModel(bakery.modelId(dirt)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aThrowWhilePublishingAStateYieldsThePlaceholderAndLeavesTheThreadServing() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null),
                new PackBlocks(state -> {
                    if (state.equals(stone)) {
                        throw new IllegalStateException("no pack id for " + state);
                    }

                    return DIRT_PACK_ID;
                }, IntSet.of()));

        try {
            awaitBake(bakery, stone);
            assertEquals(BakedModel.solid(ModelBakery.PLACEHOLDER_COLOR), bakery.getModel(bakery.modelId(stone)));
            assertEquals(ModelBakery.NO_FLUID, bakery.fluidModelId(stone));

            awaitBake(bakery, dirt);
            assertEquals(BakedModel.solid(WHITE).withPackId(DIRT_PACK_ID), bakery.getModel(bakery.modelId(dirt)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aThrowWhilePublishingPartsYieldsThePlaceholderAndLeavesTheThreadServing() throws InterruptedException {
        AtomicBoolean throwing = new AtomicBoolean();
        ModelBakery bakery = TestBakery.start(new PartBaker(), new PackBlocks(state -> {
            if (throwing.get() && state.equals(stone)) {
                throw new IllegalStateException("no pack id for " + state);
            }

            return STONE_PACK_ID;
        }, IntSet.of()));

        try {
            awaitBake(bakery, stone);
            throwing.set(true);

            assertEquals(BakedModel.solid(ModelBakery.PLACEHOLDER_COLOR),
                    bakery.getModel(awaitPositional(bakery, stone, POSITIONS[0])));

            awaitBake(bakery, dirt);
            assertNotEquals(ModelBakery.MISSING, bakery.modelId(dirt));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aStateWithNoFluidPublishesNoFluidModel() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null));

        try {
            awaitBake(bakery, stone);

            assertEquals(ModelBakery.NO_FLUID, bakery.fluidModelId(stone));
            assertEquals(1, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aStateWithAFluidPublishesASecondModelId() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(
                state -> new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE)));

        try {
            awaitBake(bakery, stone);

            assertNotEquals(ModelBakery.MISSING, bakery.fluidModelId(stone));
            assertNotEquals(bakery.modelId(stone), bakery.fluidModelId(stone));
            assertEquals(BakedModel.solid(BLUE), bakery.getModel(bakery.fluidModelId(stone)));
            assertEquals(BOTH_MODELS, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    @SuppressWarnings("ReferenceEquality")
    void aSubmergedTwinAnswersForTheFluidModelAndEveryOtherModelAnswersItself() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> state == stone
                ? new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE), BakedModel.solid(GREEN))
                : new BakedState(BakedModel.solid(BLUE), null, BakedModel.solid(GREEN)));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            int twin = bakery.submergedModelId(bakery.fluidModelId(stone));
            assertEquals(BakedModel.solid(GREEN), bakery.getModel(twin));
            assertEquals(twin, bakery.submergedModelId(bakery.modelId(dirt)));
            assertEquals(bakery.modelId(stone), bakery.submergedModelId(bakery.modelId(stone)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void twoStatesWithTheSameBlockAndFluidShareBothIds() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(
                state -> new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE)));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            assertEquals(bakery.modelId(stone), bakery.modelId(dirt));
            assertEquals(bakery.fluidModelId(stone), bakery.fluidModelId(dirt));
            assertEquals(BOTH_MODELS, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    @SuppressWarnings("ReferenceEquality")
    void twoStatesThePackTellsApartTakeTheirOwnModelsAndIds() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null),
                new PackBlocks(state -> state == stone ? STONE_PACK_ID : DIRT_PACK_ID, IntSet.of()));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            assertNotEquals(bakery.modelId(stone), bakery.modelId(dirt));
            assertEquals(STONE_PACK_ID, bakery.getModel(bakery.modelId(stone)).packId());
            assertEquals(DIRT_PACK_ID, bakery.getModel(bakery.modelId(dirt)).packId());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void twoStatesThePackGivesOneIdShareOneModel() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null),
                new PackBlocks(state -> STONE_PACK_ID, IntSet.of()));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            assertEquals(bakery.modelId(stone), bakery.modelId(dirt));
            assertEquals(1, bakery.getModelCount());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aFluidModelAndItsSubmergedTwinTakeTheFluidsIdAndTheBlockModelTheStatesId() throws InterruptedException {
        BlockState waterloggedSlab = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        ModelBakery bakery = TestBakery.start(
                state -> new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE), BakedModel.solid(GREEN)),
                new PackBlocks(state -> state.is(Blocks.WATER) ? WATER_PACK_ID : SLAB_PACK_ID, IntSet.of()));

        try {
            awaitBake(bakery, waterloggedSlab);

            int fluid = bakery.fluidModelId(waterloggedSlab);
            assertEquals(SLAB_PACK_ID, bakery.getModel(bakery.modelId(waterloggedSlab)).packId());
            assertEquals(WATER_PACK_ID, bakery.getModel(fluid).packId());
            assertEquals(WATER_PACK_ID, bakery.getModel(bakery.submergedModelId(fluid)).packId());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void theModelsOfAnIdThePackMovesCarryTheFlagAndNoOtherDoes() throws InterruptedException {
        BlockState waterloggedSlab = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        ModelBakery bakery = TestBakery.start(
                state -> new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE), BakedModel.solid(GREEN)),
                new PackBlocks(state -> state.is(Blocks.WATER) ? WATER_PACK_ID : SLAB_PACK_ID,
                        IntSet.of(WATER_PACK_ID)));

        try {
            awaitBake(bakery, waterloggedSlab);

            int fluid = bakery.fluidModelId(waterloggedSlab);
            assertFalse(isMoved(bakery, bakery.modelId(waterloggedSlab)));
            assertTrue(isMoved(bakery, fluid));
            assertTrue(isMoved(bakery, bakery.submergedModelId(fluid)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void everyVariantOfAMovedWeightedStateCarriesTheFlag() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null, null,
                List.of(new WeightedModel(BakedModel.solid(BLUE), LIGHT_WEIGHT),
                        new WeightedModel(BakedModel.solid(GREEN), HEAVY_WEIGHT)),
                false), new PackBlocks(state -> STONE_PACK_ID, IntSet.of(STONE_PACK_ID)));

        try {
            awaitBake(bakery, stone);

            int[] table = bakery.getModel(bakery.modelId(stone)).variants();
            assertTrue(isMoved(bakery, bakery.modelId(stone)));
            assertTrue(isMoved(bakery, table[1]));
            assertTrue(isMoved(bakery, table[BakedModel.VARIANT_WORDS + 1]));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aPackThatDeclaresNothingMovesNoModel() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(
                state -> new BakedState(BakedModel.solid(WHITE), BakedModel.solid(BLUE), BakedModel.solid(GREEN)),
                new PackBlocks(state -> STONE_PACK_ID, IntSet.of()));

        try {
            awaitBake(bakery, stone);

            int fluid = bakery.fluidModelId(stone);
            assertFalse(isMoved(bakery, bakery.modelId(stone)));
            assertFalse(isMoved(bakery, fluid));
            assertFalse(isMoved(bakery, bakery.submergedModelId(fluid)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void anIdIsVisibleOnlyOnceTheModelCountCoversIt() throws InterruptedException {
        AtomicInteger color = new AtomicInteger();
        ModelBakery bakery = TestBakery.start(state -> new BakedState(
                BakedModel.solid(color.incrementAndGet()), BakedModel.solid(color.incrementAndGet())));
        List<BlockState> states = BuiltInRegistries.BLOCK.stream()
                .flatMap(block -> block.getStateDefinition().getPossibleStates().stream())
                .limit(RACED_STATE_COUNT)
                .toList();

        try {
            CountDownLatch served = new CountDownLatch(states.size());
            for (BlockState state : states) {
                bakery.request(state, served::countDown);
            }

            while (served.getCount() > 0) {
                for (BlockState state : states) {
                    int block = bakery.modelId(state);
                    int fluid = bakery.fluidModelId(state);
                    int count = bakery.getModelCount();

                    assertTrue(block < count, "block model " + block + " visible at count " + count);
                    assertTrue(fluid < count, "fluid model " + fluid + " visible at count " + count);
                }
            }
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aWeightedStatePublishesEveryVariantAndATableOfCumulativeWeights() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null, null,
                List.of(new WeightedModel(BakedModel.solid(BLUE), LIGHT_WEIGHT),
                        new WeightedModel(BakedModel.solid(GREEN), HEAVY_WEIGHT)),
                false));

        try {
            awaitBake(bakery, stone);

            int[] table = bakery.getModel(bakery.modelId(stone)).variants();
            assertEquals(2 * BakedModel.VARIANT_WORDS, table.length);
            assertEquals(LIGHT_WEIGHT, table[0]);
            assertEquals(BakedModel.solid(BLUE), bakery.getModel(table[1]));
            assertEquals(LIGHT_WEIGHT + HEAVY_WEIGHT, table[2]);
            assertEquals(BakedModel.solid(GREEN), bakery.getModel(table[3]));
            assertFalse(bakery.isPositional(stone));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aPieceWithAnOverlayAnswersItsLayer() throws InterruptedException {
        BakedModel layer = sideLayer(GREEN);
        ModelBakery bakery = TestBakery.start(state -> new BakedState(
                BakedModel.solid(WHITE).withPieces(List.of(BakedModel.solid(BLUE).withOverlay(layer))), null));

        try {
            awaitBake(bakery, stone);
            int pieceId = bakery.pieceIds(bakery.modelId(stone))[0];

            assertEquals(layer, bakery.getModel(bakery.overlayModelId(pieceId)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aModelWithAnOverlayAnswersItsLayerAndAModelWithoutAnswersNone() throws InterruptedException {
        BakedModel layer = sideLayer(GREEN);
        ModelBakery bakery = TestBakery.start(state -> new BakedState(state.equals(stone)
                ? BakedModel.solid(WHITE).withOverlay(layer) : BakedModel.solid(WHITE), null));

        try {
            awaitBake(bakery, stone);
            awaitBake(bakery, dirt);

            int overlayId = bakery.overlayModelId(bakery.modelId(stone));
            assertNotEquals(ModelBakery.NO_OVERLAY, overlayId);
            assertEquals(layer, bakery.getModel(overlayId));
            assertTrue(bakery.getModel(overlayId).isLayer());
            assertEquals(ModelBakery.NO_OVERLAY, bakery.overlayModelId(bakery.modelId(dirt)));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aWeightedStateWithAnOverlayPicksItsLayerByTheSameWeights() throws InterruptedException {
        BakedModel layer = sideLayer(GREEN);
        BakedModel bare = BakedModel.solid(BLUE);
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null, null,
                List.of(new WeightedModel(BakedModel.solid(WHITE).withOverlay(layer), LIGHT_WEIGHT),
                        new WeightedModel(bare, HEAVY_WEIGHT)),
                false));

        try {
            awaitBake(bakery, stone);

            int overlayId = bakery.overlayModelId(bakery.modelId(stone));
            BakedModel overlay = bakery.getModel(overlayId);
            int[] table = overlay.variants();
            assertTrue(overlay.isLayer());
            assertEquals(ModelMetadata.present(layer.metadata()), ModelMetadata.present(overlay.metadata()));
            assertEquals(FaceMask.NORTH, ModelMetadata.occluding(overlay.metadata()));
            assertEquals(ModelMetadata.overlapping(bakery.getModel(bakery.modelId(stone)).metadata())
                    & ModelMetadata.present(overlay.metadata()), ModelMetadata.overlapping(overlay.metadata()));
            assertEquals(FaceMask.NONE, overlay.solidFaces());
            assertEquals(LIGHT_WEIGHT, table[0]);
            assertEquals(layer, bakery.getModel(table[1]));
            assertEquals(LIGHT_WEIGHT + HEAVY_WEIGHT, table[2]);
            assertEquals(BakedModel.emptyLayer(bare), bakery.getModel(table[3]));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aWeightedStateIsSolidOnlyOnTheFacesEveryVariantHoldsSolid() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null, null,
                List.of(new WeightedModel(BakedModel.solid(BLUE), LIGHT_WEIGHT),
                        new WeightedModel(BakedModel.solid(CLEAR_GREEN), HEAVY_WEIGHT)),
                false));

        try {
            awaitBake(bakery, stone);

            int[] table = bakery.getModel(bakery.modelId(stone)).variants();
            assertEquals(FaceMask.ALL, bakery.getModel(table[1]).solidFaces());
            assertEquals(FaceMask.NONE, bakery.getModel(bakery.modelId(stone)).solidFaces());
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aSingleVariantStateKeepsOneModelAndNoTable() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(state -> new BakedState(BakedModel.solid(WHITE), null));

        try {
            awaitBake(bakery, stone);

            assertArrayEquals(new int[0], bakery.getModel(bakery.modelId(stone)).variants());
            assertEquals(BakedModel.solid(WHITE), bakery.getModel(bakery.modelId(stone)));
            assertFalse(bakery.isPositional(stone));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void aPositionalStateTakesThePartsItsBlockSeedSelects() throws InterruptedException {
        BlockState upperDoor = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        ModelBakery bakery = TestBakery.start(new PartBaker());

        try {
            awaitBake(bakery, upperDoor);
            awaitBake(bakery, stone);
            assertTrue(bakery.isPositional(upperDoor));

            for (int[] at : POSITIONS) {
                int doorPart = new SingleThreadedRandomSource(Mth.getSeed(at[0], at[1] - 1, at[2]))
                        .nextInt(PART_COLORS.length);
                assertEquals(BakedModel.solid(PART_COLORS[doorPart]),
                        bakery.getModel(awaitPositional(bakery, upperDoor, at)), "door at y " + at[1]);

                int stonePart = new SingleThreadedRandomSource(Mth.getSeed(at[0], at[1], at[2]))
                        .nextInt(PART_COLORS.length);
                assertEquals(BakedModel.solid(PART_COLORS[stonePart]),
                        bakery.getModel(awaitPositional(bakery, stone, at)), "stone at y " + at[1]);
            }
        } finally {
            bakery.stop();
        }
    }

    @Test
    @SuppressWarnings("ReferenceEquality")
    void aCoarseTwinAnswersForItsStatesModelAndEveryOtherModelAnswersItself() throws InterruptedException {
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
        ModelBakery bakery = TestBakery.start(new StateBaker() {
            @Override
            public BakedState bake(BlockState state) {
                return new BakedState(BakedModel.solid(state == leaves ? GREEN : WHITE), null);
            }

            @Override
            public @Nullable BakedState bakeCoarseTwin(BlockState state) {
                return state == leaves ? new BakedState(BakedModel.solid(BLUE), null) : null;
            }
        });

        try {
            awaitBake(bakery, leaves);
            awaitBake(bakery, stone);

            int leavesId = bakery.modelId(leaves);
            assertNotEquals(leavesId, bakery.coarseModelId(leavesId));
            assertEquals(BakedModel.solid(GREEN), bakery.getModel(leavesId));
            assertEquals(BakedModel.solid(BLUE), bakery.getModel(bakery.coarseModelId(leavesId)));
            assertEquals(bakery.modelId(stone), bakery.coarseModelId(bakery.modelId(stone)));
            assertEquals(ModelBakery.MISSING, bakery.coarseModelId(ModelBakery.MISSING));
        } finally {
            bakery.stop();
        }
    }

    @Test
    void thePartsOfAPositionalStateTakeTheirOwnCoarseTwin() throws InterruptedException {
        ModelBakery bakery = TestBakery.start(new PartBaker(true));

        try {
            awaitBake(bakery, stone);

            for (int[] at : POSITIONS) {
                int partsId = awaitPositional(bakery, stone, at);
                assertNotEquals(partsId, bakery.coarseModelId(partsId), "stone at y " + at[1]);
                assertEquals(BakedModel.solid(BLUE), bakery.getModel(bakery.coarseModelId(partsId)));
            }
        } finally {
            bakery.stop();
        }
    }

    private static int awaitPositional(ModelBakery bakery, BlockState state, int[] at) throws InterruptedException {
        CountDownLatch served = new CountDownLatch(1);
        int modelId = bakery.positionalModelId(state, at[0], at[1], at[2], served::countDown);
        if (modelId != ModelBakery.MISSING) {
            return modelId;
        }

        assertTrue(served.await(SECONDS, TimeUnit.SECONDS), "the variant of " + state + " never landed");
        return bakery.positionalModelId(state, at[0], at[1], at[2], () -> { });
    }

    private static final class PartBaker implements StateBaker {
        private final List<Object> parts = new ArrayList<>();
        private final boolean isTwinned;

        private PartBaker() {
            this(false);
        }

        private PartBaker(boolean isTwinned) {
            this.isTwinned = isTwinned;
            for (int part = 0; part < PART_COLORS.length; part++) {
                parts.add(new Object());
            }
        }

        @Override
        public BakedState bake(BlockState state) {
            return new BakedState(BakedModel.solid(WHITE), null, null, List.of(), true);
        }

        @Override
        public void pick(BlockState state, RandomSource random, List<Object> picked) {
            picked.add(parts.get(random.nextInt(parts.size())));
        }

        @Override
        public BakedModel bakeParts(BlockState state, List<Object> picked) {
            return BakedModel.solid(PART_COLORS[parts.indexOf(picked.getFirst())]);
        }

        @Override
        public @Nullable BakedModel bakeCoarseTwinParts(BlockState state, List<Object> picked) {
            return isTwinned ? BakedModel.solid(BLUE) : null;
        }
    }

    private static BakedModel sideLayer(int argb) {
        BakedModel solid = BakedModel.solid(argb);
        return solid.withMetadata(ModelMetadata.pack(FaceMask.NORTH, FaceMask.NONE, FaceMask.NONE, 0, 0)).asLayer();
    }

    private static boolean isMoved(ModelBakery bakery, int modelId) {
        return ModelMetadata.has(bakery.getModel(modelId).metadata(), ModelMetadata.MOVED);
    }

    private static void awaitBake(ModelBakery bakery, BlockState state) throws InterruptedException {
        CountDownLatch served = new CountDownLatch(1);
        if (bakery.request(state, served::countDown) == ModelBakery.MISSING) {
            assertTrue(served.await(SECONDS, TimeUnit.SECONDS), "the bake of " + state + " never landed");
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
