package com.eminus.model.client;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

import com.eminus.model.ModelBakery;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.client.game.GameModels;
import com.eminus.model.port.BlockModels;
import com.eminus.model.port.ModelQuad;
import com.eminus.model.port.Sprite;
import com.eminus.model.raster.ShapeDivergence;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public final class ShapeReading {
    public static final String FILE_NAME = "eminus-shapes.csv";
    public static final String CLASSES_FILE_NAME = "eminus-shape-classes.csv";

    public static final int STATES = 0;
    public static final int DRAWN = 1;
    public static final int EXACT = 2;
    public static final int FLATTENED = 3;
    public static final int BOUNDS_OFF = 4;
    public static final int LOST = 5;
    public static final int TILTED = 6;
    public static final int BLADED = 7;
    public static final int UNDRAWN = 8;
    public static final int FLUIDS = 9;
    public static final int FLUIDS_OFF = 10;
    public static final int CLASSES = 11;
    private static final int FIELD_COUNT = 12;

    private static final String THREAD_NAME = "eminus-shape-reading";
    private static final float EPSILON = 1.0E-3F;
    private static final int ALL_MODELS = Integer.MAX_VALUE;
    private static final float NO_FLUID = -1.0F;
    private static final String SEPARATOR = ",";
    private static final String QUOTE = "\"";
    private static final String FACE_SEPARATOR = "|";
    private static final String ABSENT = "";
    private static final String NUMBER = "%.4f";
    private static final Direction[] FACES = Direction.values();

    private static final String STATE_HEADER = "block,state,class,model,positional,quads,planes,tilted,blades,"
            + "lost_faces,depth_down,depth_up,depth_north,depth_south,depth_west,depth_east,"
            + "bounds_x,bounds_y,bounds_z,bladed,blade_scale,fluid_height,fluid_top,loose_blades,blade_offset";
    private static final String CLASS_HEADER = "class,states,depth,depth_state,bounds_x,bounds_y,bounds_z,"
            + "planes,tilted_states,lost_states,bladed_states,blade_scale,undrawn_states,fluid_off";

    public static CompletableFuture<List<long[]>> start() {
        Minecraft client = Minecraft.getInstance();
        ClientBakery baking = ClientBakery.start(client);
        BlockModels models = GameModels.of(client, baking.areLeavesSeeThrough()).blocks();
        Path directory = client.gameDirectory.toPath();

        CompletableFuture<List<long[]>> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                result.complete(run(baking.bakery(), models, directory));
            } catch (RuntimeException failure) {
                result.completeExceptionally(failure);
            } finally {
                baking.stop();
            }
        }, THREAD_NAME);
        thread.setDaemon(true);
        thread.start();
        return result;
    }

    private static List<long[]> run(ModelBakery bakery, BlockModels models, Path directory) {
        List<BlockState> states = ModelReading.everyState();
        ModelReading.bake(bakery, states, ALL_MODELS);

        long[] summary = new long[FIELD_COUNT];
        Map<String, ClassRow> classes = new TreeMap<>();
        List<ModelQuad> quads = new ArrayList<>();

        try (BufferedWriter writer = Files.newBufferedWriter(directory.resolve(FILE_NAME))) {
            writer.write(STATE_HEADER);
            writer.newLine();

            for (BlockState state : states) {
                gameQuads(models, state, quads);
                boolean isPositional = bakery.isPositional(state);
                int modelId = bakedModelId(bakery, state, isPositional);
                BakedModel baked = bakery.getModel(modelId);
                ShapeDivergence divergence = ShapeDivergence.measure(quads, baked, ShapeReading::spriteColumns);
                FluidState fluid = state.getFluidState();
                float fluidHeightVoxels = fluid.isEmpty() ? NO_FLUID : fluid.getOwnHeight();
                float fluidTop = fluid.isEmpty() ? NO_FLUID : fluidTop(bakery, state, baked);
                writeState(writer, state, modelId, isPositional, divergence, fluidHeightVoxels, fluidTop);
                count(summary, state, divergence, fluidHeightVoxels, fluidTop);
                classes.computeIfAbsent(state.getBlock().getClass().getSimpleName(), name -> new ClassRow())
                        .add(state, divergence, fluidHeightVoxels, fluidTop);
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }

        writeClasses(directory.resolve(CLASSES_FILE_NAME), classes);
        summary[CLASSES] = classes.size();
        return List.of(summary);
    }

    private static void gameQuads(BlockModels models, BlockState state, List<ModelQuad> quads) {
        quads.clear();
        if (state.getRenderShape() != RenderShape.INVISIBLE) {
            models.getModel(state).quads(RandomSource.create(state.getSeed(BlockPos.ZERO)), quads);
        }
    }

    private static int bakedModelId(ModelBakery bakery, BlockState state, boolean isPositional) {
        int modelId = isPositional
                ? ModelReading.awaitBake(state, whenBaked -> bakery.positionalModelId(state, 0, 0, 0, whenBaked))
                : bakery.modelId(state);
        if (modelId < 0) {
            throw new IllegalStateException("No model was baked for " + state + ".");
        }

        return modelId;
    }

    private static float fluidTop(ModelBakery bakery, BlockState state, BakedModel baked) {
        int fluidId = bakery.fluidModelId(state);
        BakedModel surface = fluidId >= 0 ? bakery.getModel(fluidId) : baked;
        return 1.0F - surface.insets()[Direction.UP.get3DDataValue()];
    }

    private static float spriteColumns(ModelQuad quad, float uSpan) {
        Sprite sprite = quad.sprite();
        float spriteSpan = sprite.getU1() - sprite.getU0();
        return spriteSpan <= 0.0F ? 0.0F : uSpan / spriteSpan * sprite.getWidthTexels();
    }

    private static void count(long[] summary, BlockState state, ShapeDivergence divergence, float fluidHeightVoxels,
            float fluidTop) {
        summary[STATES]++;
        boolean isFlattened = divergence.deepest() >= EPSILON;
        boolean isBoundsOff = isBoundsOff(divergence);
        boolean isBladeOff = divergence.bladeCount() > 0 && (divergence.bladeDrift() >= EPSILON
                || divergence.looseBladeCount() > 0 || divergence.bladeOffset() >= EPSILON);

        if (divergence.quadCount() > 0) {
            summary[DRAWN]++;
            if (!isFlattened && !isBoundsOff && divergence.lostFaces() == 0 && divergence.tilted() == 0 && !isBladeOff) {
                summary[EXACT]++;
            }
        } else if (isUndrawn(state, divergence)) {
            summary[UNDRAWN]++;
        }

        summary[FLATTENED] += isFlattened ? 1 : 0;
        summary[BOUNDS_OFF] += isBoundsOff ? 1 : 0;
        summary[LOST] += divergence.lostFaces() != 0 ? 1 : 0;
        summary[TILTED] += divergence.tilted() > 0 ? 1 : 0;
        summary[BLADED] += divergence.bladeCount() > 0 ? 1 : 0;
        if (fluidHeightVoxels != NO_FLUID) {
            summary[FLUIDS]++;
            summary[FLUIDS_OFF] += Math.abs(fluidHeightVoxels - fluidTop) >= EPSILON ? 1 : 0;
        }
    }

    private static boolean isUndrawn(BlockState state, ShapeDivergence divergence) {
        return divergence.quadCount() == 0 && state.getRenderShape() == RenderShape.MODEL
                && state.getFluidState().isEmpty();
    }

    private static boolean isBoundsOff(ShapeDivergence divergence) {
        for (float axis : divergence.bounds()) {
            if (axis >= EPSILON) {
                return true;
            }
        }

        return false;
    }

    private static void writeState(BufferedWriter writer, BlockState state, int modelId, boolean isPositional,
            ShapeDivergence divergence, float fluidHeightVoxels, float fluidTop) throws IOException {
        StringJoiner row = new StringJoiner(SEPARATOR);
        row.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        row.add(QUOTE + state + QUOTE);
        row.add(state.getBlock().getClass().getSimpleName());
        row.add(Integer.toString(modelId));
        row.add(Boolean.toString(isPositional));
        row.add(Integer.toString(divergence.quadCount()));
        row.add(Integer.toString(divergence.planeCount()));
        row.add(Integer.toString(divergence.tilted()));
        row.add(Integer.toString(divergence.bladeCount()));
        row.add(faces(divergence.lostFaces()));
        for (float depthVoxels : divergence.depth()) {
            row.add(number(depthVoxels));
        }

        for (float axis : divergence.bounds()) {
            row.add(number(axis));
        }

        row.add(Boolean.toString(divergence.isBladed()));
        row.add(number(divergence.bladeScale()));
        row.add(fluidHeightVoxels == NO_FLUID ? ABSENT : number(fluidHeightVoxels));
        row.add(fluidTop == NO_FLUID ? ABSENT : number(fluidTop));
        row.add(Integer.toString(divergence.looseBladeCount()));
        row.add(number(divergence.bladeOffset()));
        writer.write(row.toString());
        writer.newLine();
    }

    private static void writeClasses(Path file, Map<String, ClassRow> classes) {
        try (BufferedWriter writer = Files.newBufferedWriter(file)) {
            writer.write(CLASS_HEADER);
            writer.newLine();

            for (Map.Entry<String, ClassRow> entry : classes.entrySet()) {
                ClassRow row = entry.getValue();
                StringJoiner line = new StringJoiner(SEPARATOR);
                line.add(entry.getKey());
                line.add(Integer.toString(row.stateCount));
                line.add(number(row.depthVoxels));
                line.add(QUOTE + row.depthState + QUOTE);
                for (float axis : row.bounds) {
                    line.add(number(axis));
                }

                line.add(Integer.toString(row.planeCount));
                line.add(Integer.toString(row.tilted));
                line.add(Integer.toString(row.lost));
                line.add(Integer.toString(row.bladed));
                line.add(number(row.bladeScale));
                line.add(Integer.toString(row.undrawn));
                line.add(number(row.fluidOff));
                writer.write(line.toString());
                writer.newLine();
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static String faces(int mask) {
        StringJoiner names = new StringJoiner(FACE_SEPARATOR);
        for (Direction face : FACES) {
            if ((mask & 1 << face.get3DDataValue()) != 0) {
                names.add(face.getSerializedName());
            }
        }

        return names.toString();
    }

    private static String number(float value) {
        return String.format(Locale.ROOT, NUMBER, value);
    }

    private static final class ClassRow {
        private int stateCount;
        private float depthVoxels;
        private String depthState = ABSENT;
        private final float[] bounds = new float[ShapeDivergence.AXIS_COUNT];
        private int planeCount;
        private int tilted;
        private int lost;
        private int bladed;
        private float bladeScale = ShapeDivergence.NO_BLADES;
        private int undrawn;
        private float fluidOff;

        private void add(BlockState state, ShapeDivergence divergence, float fluidHeightVoxels, float fluidTop) {
            stateCount++;
            if (divergence.deepest() > depthVoxels) {
                depthVoxels = divergence.deepest();
                depthState = state.toString();
            }

            for (int axis = 0; axis < ShapeDivergence.AXIS_COUNT; axis++) {
                bounds[axis] = Math.max(bounds[axis], divergence.bounds()[axis]);
            }

            planeCount = Math.max(planeCount, divergence.planeCount());
            tilted += divergence.tilted() > 0 ? 1 : 0;
            lost += divergence.lostFaces() != 0 ? 1 : 0;
            bladed += divergence.bladeCount() > 0 ? 1 : 0;
            if (divergence.bladeDrift() > Math.abs(bladeScale - ShapeDivergence.NO_BLADES)) {
                bladeScale = divergence.bladeScale();
            }

            undrawn += isUndrawn(state, divergence) ? 1 : 0;
            if (fluidHeightVoxels != NO_FLUID) {
                fluidOff = Math.max(fluidOff, Math.abs(fluidHeightVoxels - fluidTop));
            }
        }
    }

    private ShapeReading() {
    }
}
