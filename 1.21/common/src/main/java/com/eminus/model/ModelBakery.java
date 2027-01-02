package com.eminus.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.IntSupplier;

import com.eminus.Eminus;
import com.eminus.cell.FaceMask;
import com.eminus.cell.state.Dictionary;
import com.eminus.cell.state.IdTable;
import com.eminus.model.baked.AtlasFaces;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.baked.BakedState;
import com.eminus.model.baked.ModelMetadata;
import com.eminus.model.baked.WeightedModel;
import com.eminus.model.port.MipBlend;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

import org.jspecify.annotations.Nullable;

public final class ModelBakery implements ModelSource {
    public static final String THREAD_NAME = "eminus-bakery";
    public static final int MISSING = Dictionary.MISSING;
    public static final int NO_FLUID = -2;
    public static final int POSITIONAL = -4;
    public static final int NO_OVERLAY = -5;
    public static final int PLACEHOLDER_COLOR = 0xFFFF_00FF;

    private static final int THREAD_PRIORITY = Thread.NORM_PRIORITY - 1;
    private static final long LOW_WORD = 0xFFFF_FFFFL;
    private static final int[] NO_PIECES = new int[0];

    private record Request(BlockState state, @Nullable List<Object> parts) {
    }

    private static final class Picker {
        private final SingleThreadedRandomSource random = new SingleThreadedRandomSource(0L);
        private final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        private final List<Object> parts = new ArrayList<>();
    }

    private final StateBaker baker;
    private final PackBlocks packBlocks;
    private final MipBlend blend;
    private final Map<Integer, AtlasFaces> atlasFaces = new ConcurrentHashMap<>();
    private final Dictionary<BakedModel> models = new Dictionary<>(this::prepareAtlasFaces);
    private final Map<BlockState, Integer> idByState = new ConcurrentHashMap<>();
    private final Map<BlockState, Integer> fluidIdByState = new ConcurrentHashMap<>();
    private final Set<BlockState> positionalStates = ConcurrentHashMap.newKeySet();
    private final Set<BlockState> overlaidFluidStates = ConcurrentHashMap.newKeySet();
    private final Map<Request, Integer> idByParts = new ConcurrentHashMap<>();
    private final IdTable submergedIds = new IdTable(0, MISSING);
    private final IdTable coarseIds = new IdTable(0, MISSING);
    private final IdTable overlayIds = new IdTable(0, NO_OVERLAY);
    private final Map<Integer, Integer> oneSidedIds = new ConcurrentHashMap<>();
    private final Map<Long, Integer> inwardIds = new ConcurrentHashMap<>();
    private final Map<Integer, int[]> piecesByModel = new ConcurrentHashMap<>();
    private final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
    private final Map<Request, List<Runnable>> waiting = new HashMap<>();
    private final ThreadLocal<Picker> pickers = ThreadLocal.withInitial(Picker::new);
    private final Thread thread = new Thread(this::serve, THREAD_NAME);
    private final BakedModel placeholder = BakedModel.solid(PLACEHOLDER_COLOR);

    private volatile boolean isRunning = true;

    private ModelBakery(StateBaker baker, PackBlocks packBlocks, MipBlend blend) {
        this.baker = baker;
        this.packBlocks = packBlocks;
        this.blend = blend;
    }

    @SuppressWarnings("ThreadPriorityCheck")
    public static ModelBakery start(StateBaker baker, PackBlocks packBlocks, MipBlend blend) {
        ModelBakery bakery = new ModelBakery(baker, packBlocks, blend);
        bakery.thread.setDaemon(true);
        bakery.thread.setPriority(THREAD_PRIORITY);
        bakery.thread.start();
        return bakery;
    }

    public int modelId(BlockState state) {
        Integer known = idByState.get(state);
        return known == null ? MISSING : known;
    }

    public int fluidModelId(BlockState state) {
        Integer known = fluidIdByState.get(state);
        return known == null ? MISSING : known;
    }

    public boolean isPositional(BlockState state) {
        return positionalStates.contains(state);
    }

    public boolean isFluidOverlaid(BlockState state) {
        return overlaidFluidStates.contains(state);
    }

    public int submergedModelId(int modelId) {
        int twin = submergedIds.get(modelId);
        return twin == MISSING ? modelId : twin;
    }

    public int coarseModelId(int modelId) {
        int twin = coarseIds.get(modelId);
        return twin == MISSING ? modelId : twin;
    }

    public int[] pieceIds(int modelId) {
        int[] ids = piecesByModel.get(modelId);
        return ids == null ? NO_PIECES : ids;
    }

    public int overlayModelId(int modelId) {
        return overlayIds.get(modelId);
    }

    public int oneSidedModelId(int modelId) {
        return oneSidedIds.computeIfAbsent(modelId, id -> models.register(getModel(id).oneSided()));
    }

    public int inwardModelId(int seabedModelId, int fluidModelId) {
        long pair = (long) seabedModelId << Integer.SIZE | (fluidModelId & LOW_WORD);
        return inwardIds.computeIfAbsent(pair,
                key -> models.register(getModel(seabedModelId).inward(getModel(fluidModelId))));
    }

    @Override
    public BakedModel getModel(int modelId) {
        return Objects.requireNonNull(models.value(modelId), "model ids come from register");
    }

    @Override
    public int getModelCount() {
        return models.getSize();
    }

    @Override
    public AtlasFaces takeAtlasFaces(int modelId) {
        AtlasFaces prepared = atlasFaces.remove(modelId);
        return prepared != null ? prepared : AtlasFaces.of(getModel(modelId), blend);
    }

    private void prepareAtlasFaces(int modelId, BakedModel model) {
        atlasFaces.put(modelId, AtlasFaces.of(model, blend));
    }

    public int request(BlockState state, Runnable whenBaked) {
        int known = modelId(state);
        return known != MISSING ? known : await(new Request(state, null), () -> modelId(state), whenBaked);
    }

    public int positionalModelId(BlockState state, int blockX, int blockY, int blockZ, Runnable whenBaked) {
        Picker picker = pickers.get();
        picker.parts.clear();
        picker.random.setSeed(state.getSeed(picker.position.set(blockX, blockY, blockZ)));
        baker.pick(state, picker.random, picker.parts);

        Integer known = idByParts.get(new Request(state, picker.parts));
        if (known != null) {
            return known;
        }

        Request request = new Request(state, List.copyOf(picker.parts));
        return await(request, () -> {
            Integer published = idByParts.get(request);
            return published == null ? MISSING : published;
        }, whenBaked);
    }

    public void stop() {
        isRunning = false;
        thread.interrupt();

        try {
            thread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private int await(Request request, IntSupplier published, Runnable whenBaked) {
        synchronized (waiting) {
            int now = published.getAsInt();
            if (now != MISSING) {
                return now;
            }

            List<Runnable> waiters = waiting.get(request);
            if (waiters != null) {
                waiters.add(whenBaked);
                return MISSING;
            }

            waiters = new ArrayList<>();
            waiters.add(whenBaked);
            waiting.put(request, waiters);
            requests.add(request);
        }

        return MISSING;
    }

    private void serve() {
        while (isRunning) {
            Request request;

            try {
                request = requests.take();
            } catch (InterruptedException interrupted) {
                return;
            }

            try {
                publish(request);
            } catch (Throwable failure) {
                Eminus.LOGGER.error("Publishing the model of {} threw; the placeholder model stands in.",
                        request.state(), failure);
                publishPlaceholder(request);
            }

            answer(request);
        }
    }

    private void publish(Request request) {
        List<Object> parts = request.parts();
        if (parts == null) {
            publish(request.state(), bake(request.state()));
        } else {
            publishParts(request, parts);
        }
    }

    private void publishPlaceholder(Request request) {
        int placeholderId = models.register(placeholder);
        if (request.parts() != null) {
            idByParts.put(request, placeholderId);
            return;
        }

        BlockState state = request.state();
        positionalStates.remove(state);
        overlaidFluidStates.remove(state);
        fluidIdByState.put(state, NO_FLUID);
        idByState.put(state, placeholderId);
    }

    private BakedState bake(BlockState state) {
        try {
            return baker.bake(state);
        } catch (Throwable failure) {
            Eminus.LOGGER.error("Baking {} threw; the placeholder model stands in.", state, failure);
            return new BakedState(placeholder, null);
        }
    }

    private BakedModel bakeParts(BlockState state, List<Object> parts) {
        try {
            return baker.bakeParts(state, parts);
        } catch (Throwable failure) {
            Eminus.LOGGER.error("Baking a variant of {} threw; the placeholder model stands in.", state, failure);
            return placeholder;
        }
    }

    private @Nullable BakedState bakeCoarseTwin(BlockState state) {
        try {
            return baker.bakeCoarseTwin(state);
        } catch (Throwable failure) {
            Eminus.LOGGER.error("Baking the coarse twin of {} threw; coarser levels draw its own model.", state,
                    failure);
            return null;
        }
    }

    private @Nullable BakedModel bakeCoarseTwinParts(BlockState state, List<Object> parts) {
        try {
            return baker.bakeCoarseTwinParts(state, parts);
        } catch (Throwable failure) {
            Eminus.LOGGER.error("Baking the coarse twin of a variant of {} threw; coarser levels draw its own model.",
                    state, failure);
            return null;
        }
    }

    private void publishParts(Request request, List<Object> parts) {
        int packId = packBlocks.ids().applyAsInt(request.state());
        int partsId = register(bakeParts(request.state(), parts), packId);
        BakedModel twin = bakeCoarseTwinParts(request.state(), parts);
        if (twin != null) {
            coarseIds.put(partsId, register(twin, packId));
        }

        idByParts.put(request, partsId);
    }

    private void publish(BlockState state, BakedState baked) {
        int statePackId = packBlocks.ids().applyAsInt(state);
        int fluidPackId = packBlocks.ids().applyAsInt(state.getFluidState().createLegacyBlock());
        BakedModel fluid = baked.fluid();
        int fluidId = fluid == null ? NO_FLUID : models.register(stamped(fluid, fluidPackId));
        int blockId = registerBlock(baked, statePackId);
        BakedState twin = bakeCoarseTwin(state);
        if (twin != null) {
            coarseIds.put(blockId, registerBlock(twin, statePackId));
        }

        if (baked.submerged() != null) {
            submergedIds.put(fluid == null ? blockId : fluidId,
                    models.register(stamped(baked.submerged(), fluid == null ? statePackId : fluidPackId)));
        }

        if (baked.isPositional()) {
            positionalStates.add(state);
        }

        if (baker.isFluidOverlaid(state)) {
            overlaidFluidStates.add(state);
        }

        fluidIdByState.put(state, fluidId);
        idByState.put(state, blockId);
    }

    private int registerBlock(BakedState baked, int packId) {
        return baked.variants().isEmpty() ? register(baked.block(), packId) : registerVariants(baked, packId);
    }

    private int register(BakedModel model, int packId) {
        int modelId = models.register(stamped(model, packId));
        if (!model.pieces().isEmpty() && !piecesByModel.containsKey(modelId)) {
            int[] ids = new int[model.pieces().size()];
            for (int piece = 0; piece < ids.length; piece++) {
                ids[piece] = register(model.pieces().get(piece), packId);
            }

            piecesByModel.put(modelId, ids);
        }

        BakedModel overlay = model.overlay();
        if (overlay != null && overlayIds.get(modelId) == NO_OVERLAY) {
            overlayIds.put(modelId, models.register(stamped(overlay, packId)));
        }

        return modelId;
    }

    private int registerVariants(BakedState baked, int packId) {
        List<WeightedModel> variants = baked.variants();
        int[] table = new int[variants.size() * BakedModel.VARIANT_WORDS];
        int[] overlayTable = new int[table.length];
        int upperBound = 0;
        int solid = FaceMask.ALL;
        int layered = FaceMask.NONE;

        for (int entry = 0; entry < variants.size(); entry++) {
            WeightedModel variant = variants.get(entry);
            BakedModel model = stamped(variant.model(), packId);
            BakedModel overlay = variant.model().overlay();
            upperBound += variant.weight();
            solid &= model.solidFaces();
            table[entry * BakedModel.VARIANT_WORDS] = upperBound;
            table[entry * BakedModel.VARIANT_WORDS + 1] = models.register(model);
            overlayTable[entry * BakedModel.VARIANT_WORDS] = upperBound;
            overlayTable[entry * BakedModel.VARIANT_WORDS + 1] = models.register(stamped(
                    overlay == null ? BakedModel.emptyLayer(variant.model()) : overlay, packId));
            layered |= overlay == null ? FaceMask.NONE : ModelMetadata.present(overlay.metadata());
        }

        BakedModel first = variants.getFirst().model();
        int weightedId = models.register(stamped(first, packId).withVariants(table, solid));
        if (layered != FaceMask.NONE && overlayIds.get(weightedId) == NO_OVERLAY) {
            BakedModel overlay = first.overlay() == null ? BakedModel.emptyLayer(first) : first.overlay();
            int metadata = overlay.metadata();
            int word = ModelMetadata.pack(layered, ModelMetadata.occluding(first.metadata()) & layered,
                    FaceMask.NONE, ModelMetadata.emission(metadata), metadata & ModelMetadata.FLAGS);
            overlayIds.put(weightedId, models.register(
                    stamped(overlay.withMetadata(word), packId).withVariants(overlayTable, FaceMask.NONE)));
        }

        return weightedId;
    }

    private BakedModel stamped(BakedModel model, int packId) {
        BakedModel stamped = model.withPackId(packId).solidUnder(blend);
        return packBlocks.moved().contains(packId) ? stamped.withMetadata(stamped.metadata() | ModelMetadata.MOVED)
                : stamped;
    }

    private void answer(Request request) {
        List<Runnable> waiters;
        synchronized (waiting) {
            waiters = waiting.remove(request);
        }

        if (waiters == null) {
            return;
        }

        for (Runnable waiter : waiters) {
            try {
                waiter.run();
            } catch (Throwable failure) {
                Eminus.LOGGER.error("A waiter on the bake of {} threw.", request.state(), failure);
            }
        }
    }
}
