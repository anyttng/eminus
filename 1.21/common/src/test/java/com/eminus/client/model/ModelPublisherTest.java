package com.eminus.client.model;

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
import com.eminus.model.BakedModel;
import com.eminus.model.ModelSource;
import com.eminus.model.VanillaMipBlend;

import org.junit.jupiter.api.Test;

class ModelPublisherTest {
    private static final int MODEL_COUNT = 3000;
    private static final int MAX_TEXTURE_SIDE_TEXELS = 16384;
    private static final int OPAQUE = 0xFF00_0000;
    private static final int CALL_CEILING = 1_000_000;
    private static final int START_CELLS = ModelPublisher.START_ATLAS_CELLS_PER_SIDE;
    private static final int START_MODEL_COUNT = START_CELLS * START_CELLS / BakedModel.FACE_COUNT;

    @Test
    void oneFrameLeavesWorkForTheNext() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0, VanillaMipBlend.BLEND);

        publisher.publish();

        assertTrue(publisher.getPublishedCount() < MODEL_COUNT);
        assertEquals(publisher.getPublishedCount(), publisher.getCoveredModelCount());
    }

    @Test
    void everyPublishedModelIsInTheAtlasAfterEveryFrame() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0, VanillaMipBlend.BLEND);

        int callCount = 0;
        while (publisher.getCoveredModelCount() < MODEL_COUNT && callCount < CALL_CEILING) {
            publisher.publish();
            callCount++;
            assertAtlasHolds(recording, publisher);
        }

        assertEquals(MODEL_COUNT, publisher.getPublishedCount());
    }

    @Test
    void theAtlasGrowsOnceToFitWhatIsBaked() {
        RecordingGpu recording = new RecordingGpu();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), models(MODEL_COUNT), 0, VanillaMipBlend.BLEND);

        publisher.publishAll();

        assertEquals(MODEL_COUNT, publisher.getPublishedCount());
        assertEquals(1, publisher.getGrowthCount());
        assertEquals(START_MODEL_COUNT, publisher.getReuploadCount());
        assertAtlasHolds(recording, publisher);
    }

    @Test
    void modelsBakedAfterTheAtlasFilledAreMovedWithTheOnesBefore() {
        RecordingGpu recording = new RecordingGpu();
        List<BakedModel> baked = new ArrayList<>();
        ModelPublisher publisher = ModelPublisher.start(recording.gpu(), source(baked), 0, VanillaMipBlend.BLEND);
        int first = START_MODEL_COUNT;
        addModels(baked, first);
        publisher.publishAll();
        Texture small = publisher.getAtlas().getColor();

        addModels(baked, 1);
        publisher.publishAll();

        assertEquals(first + 1, publisher.getPublishedCount());
        assertEquals(first, publisher.getReuploadCount());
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
        };
    }

    private static final class RecordingGpu {
        private final Map<Texture, Set<Integer>> cells = new HashMap<>();
        private final Set<Texture> closed = new HashSet<>();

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

        private Object answer(Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "assertRenderThread" -> null;
                case "getMaxTextureSideTexels" -> MAX_TEXTURE_SIDE_TEXELS;
                case "buffer" -> stub(Buffer.class);
                case "texelView" -> stub(TexelView.class);
                case "texture" -> new RecordedTexture((Format) arguments[2], (int) arguments[3]);
                case "write" -> {
                    if (arguments[0] instanceof Texture texture && (int) arguments[1] == 0) {
                        int cellsPerSide = texture.getWidthTexels() / BakedModel.FACE_SIDE_TEXELS;
                        int cell = (int) arguments[3] / BakedModel.FACE_SIDE_TEXELS * cellsPerSide
                                + (int) arguments[2] / BakedModel.FACE_SIDE_TEXELS;
                        cells.computeIfAbsent(texture, written -> new HashSet<>()).add(cell);
                    }

                    yield null;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            };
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
