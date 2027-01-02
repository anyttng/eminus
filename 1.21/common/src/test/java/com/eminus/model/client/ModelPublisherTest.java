package com.eminus.model.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.eminus.gpu.Format;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.texture.Texture;
import com.eminus.model.ModelSource;
import com.eminus.model.baked.AtlasFaces;
import com.eminus.model.baked.BakedModel;
import com.eminus.model.rig.VanillaMipBlend;

import org.junit.jupiter.api.Test;

class ModelPublisherTest {
    private static final int MODEL_COUNT = 3000;
    private static final int MAX_TEXTURE_SIDE_TEXELS = 16384;
    private static final int OPAQUE = 0xFF00_0000;
    private static final int CALL_CEILING = 1_000_000;
    private static final int START_CELLS = ModelPublisher.START_ATLAS_CELLS_PER_SIDE;
    private static final int START_MODEL_COUNT = START_CELLS * START_CELLS / BakedModel.FACE_COUNT;
    private static final int TEXTURES_PER_ATLAS = 2;

    @Test
    void oneFrameLeavesWorkForTheNext() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0);

        publisher.publish();

        assertTrue(publisher.getPublishedCount() < MODEL_COUNT);
        assertEquals(publisher.getPublishedCount(), publisher.getCoveredModelCount());
    }

    @Test
    void everyPublishedModelIsInTheAtlasAfterEveryFrame() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0);

        int callCount = 0;
        while (publisher.getCoveredModelCount() < MODEL_COUNT && callCount < CALL_CEILING) {
            publisher.publish();
            callCount++;
            assertAtlasHolds(recording, publisher);
        }

        assertEquals(MODEL_COUNT, publisher.getPublishedCount());
    }

    @Test
    void theAtlasGrowsOnceToFitWhatIsBakedAndWritesEachModelOnce() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0);

        publisher.publishAll();

        assertEquals(MODEL_COUNT, publisher.getPublishedCount());
        assertEquals(1, publisher.getGrowthCount());
        assertEquals(MODEL_COUNT * BakedModel.FACE_COUNT * TEXTURES_PER_ATLAS, recording.getFaceWriteCount());
        assertAtlasHolds(recording, publisher);
    }

    @Test
    void modelsBakedAfterTheAtlasFilledAreCopiedWithTheOnesBefore() {
        RecordingGpu recording = new RecordingGpu();
        List<BakedModel> baked = new ArrayList<>();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), source(baked), 0);
        int first = START_MODEL_COUNT;
        addModels(baked, first);
        publisher.publishAll();
        Texture small = publisher.getAtlas().getColor();

        addModels(baked, 1);
        publisher.publishAll();

        assertEquals(first + 1, publisher.getPublishedCount());
        assertEquals((first + 1) * BakedModel.FACE_COUNT * TEXTURES_PER_ATLAS, recording.getFaceWriteCount());
        assertTrue(recording.isClosed(small));
        assertAtlasHolds(recording, publisher);
    }

    private static void assertAtlasHolds(RecordingGpu recording, ModelPublisher publisher) {
        Texture color = publisher.getAtlas().getColor();
        assertFalse(recording.isClosed(color));
        Set<Integer> cells = recording.cells(color);
        for (int cell = 0; cell < publisher.getPublishedCount() * BakedModel.FACE_COUNT; cell++) {
            assertTrue(cells.contains(cell), "cell " + cell + " of " + publisher.getPublishedCount() + " published models");
        }
    }

    private static ModelSource models(int count) {
        List<BakedModel> baked = new ArrayList<>();
        addModels(baked, count);
        return source(baked);
    }

    private static void addModels(List<BakedModel> baked, int count) {
        for (int added = 0; added < count; added++) {
            baked.add(BakedModel.solid(OPAQUE | baked.size()));
        }
    }

    private static ModelSource source(List<BakedModel> baked) {
        return new ModelSource() {
            @Override
            public int getModelCount() {
                return baked.size();
            }

            @Override
            public BakedModel getModel(int modelId) {
                return baked.get(modelId);
            }

            @Override
            public AtlasFaces takeAtlasFaces(int modelId) {
                return AtlasFaces.of(baked.get(modelId), VanillaMipBlend.BLEND);
            }
        };
    }

    private static final class RecordingGpu {
        private final Map<Texture, Set<Integer>> cells = new HashMap<>();
        private final Set<Texture> closed = new HashSet<>();
        private int faceWriteCount;

        Gpu gpu() {
            return (Gpu) Proxy.newProxyInstance(Gpu.class.getClassLoader(), new Class<?>[] {Gpu.class},
                    (proxy, method, arguments) -> answer(method, arguments));
        }

        Set<Integer> cells(Texture texture) {
            return cells.getOrDefault(texture, Set.of());
        }

        boolean isClosed(Texture texture) {
            return closed.contains(texture);
        }

        int getFaceWriteCount() {
            return faceWriteCount;
        }

        private Object answer(Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "assertRenderThread" -> null;
                case "getMaxTextureSideTexels" -> MAX_TEXTURE_SIDE_TEXELS;
                case "buffer" -> stub(Buffer.class);
                case "texelView" -> stub(TexelView.class);
                case "texture" -> new RecordedTexture((Format) arguments[2], (int) arguments[3]);
                case "write" -> {
                    if (arguments[0] instanceof Texture texture && (int) arguments[1] == 0) {
                        writeCells(texture, (int) arguments[2], (int) arguments[3], (int) arguments[4],
                                (int) arguments[5]);
                    }

                    yield null;
                }
                case "copy" -> {
                    if (arguments[0] instanceof Texture source && (int) arguments[2] == 0) {
                        copyCells(source, (Texture) arguments[1], (int) arguments[3], (int) arguments[4],
                                (int) arguments[5], (int) arguments[6], (int) arguments[7], (int) arguments[8]);
                    }

                    yield null;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            };
        }

        private void writeCells(Texture texture, int xTexels, int yTexels, int widthTexels, int heightTexels) {
            Set<Integer> written = cells.computeIfAbsent(texture, unwritten -> new HashSet<>());
            for (int y = 0; y < heightTexels; y += BakedModel.FACE_SIDE_TEXELS) {
                for (int x = 0; x < widthTexels; x += BakedModel.FACE_SIDE_TEXELS) {
                    written.add(cellAt(texture, xTexels + x, yTexels + y));
                    faceWriteCount++;
                }
            }
        }

        private void copyCells(Texture source, Texture target, int sourceX, int sourceY, int targetX, int targetY,
                int widthTexels, int heightTexels) {
            Set<Integer> held = cells(source);
            Set<Integer> copied = cells.computeIfAbsent(target, written -> new HashSet<>());
            for (int y = 0; y < heightTexels; y += BakedModel.FACE_SIDE_TEXELS) {
                for (int x = 0; x < widthTexels; x += BakedModel.FACE_SIDE_TEXELS) {
                    if (held.contains(cellAt(source, sourceX + x, sourceY + y))) {
                        copied.add(cellAt(target, targetX + x, targetY + y));
                    }
                }
            }
        }

        private static int cellAt(Texture texture, int xTexels, int yTexels) {
            int cellsPerSide = texture.getWidthTexels() / BakedModel.FACE_SIDE_TEXELS;
            return yTexels / BakedModel.FACE_SIDE_TEXELS * cellsPerSide + xTexels / BakedModel.FACE_SIDE_TEXELS;
        }

        private static <T> T stub(Class<T> type) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                    (proxy, method, arguments) -> method.getReturnType() == long.class ? (Object) 0L : null));
        }

        private final class RecordedTexture implements Texture {
            private final Format format;
            private final int sideTexels;

            private RecordedTexture(Format format, int sideTexels) {
                this.format = format;
                this.sideTexels = sideTexels;
            }

            @Override
            public int getWidthTexels() {
                return sideTexels;
            }

            @Override
            public int getHeightTexels() {
                return sideTexels;
            }

            @Override
            public Format getFormat() {
                return format;
            }

            @Override
            public void close() {
                closed.add(this);
            }
        }
    }
}
