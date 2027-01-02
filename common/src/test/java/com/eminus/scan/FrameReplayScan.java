package com.eminus.scan;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.far.replay.CurrentCode;
import com.eminus.render.far.replay.FrameCandidate;
import com.eminus.render.far.replay.FrameScene;
import com.eminus.render.far.replay.WrittenCommands;
import com.eminus.render.tree.output.RenderList;

import org.junit.jupiter.api.Test;

class FrameReplayScan {
    private static final Path REPORT = Path.of(System.getProperty("eminus.reports", "build/reports"))
            .resolve("scan").resolve("frame-replay.txt");
    private static final List<String> SCENES = List.of("ground", "high");
    private static final int WARM_UP_ROUNDS = 150;
    private static final int TIMED_ROUNDS = 300;
    private static final int ROUND_FRAMES = 10;
    private static final int ROUND_SORTS = 2;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    @Test
    void timeTheRecordedFrames() throws IOException {
        List<String> rows = new ArrayList<>();
        for (String name : SCENES) {
            FrameScene scene = load(name);
            rows.add(String.format(Locale.ROOT, "scene=%s listed=%d held=%d commands=%d java=%s", name,
                    scene.list().meshes().size(), scene.held().size(), scene.recorded().getCount(),
                    Runtime.version()));
            rows.addAll(timeScene(name, scene, createCandidates()));
        }

        Files.createDirectories(REPORT.getParent());
        Files.write(REPORT, rows);
    }

    private static FrameScene load(String name) throws IOException {
        String path = "/scan/frame-replay/" + name + ".bin.gz";
        try (InputStream file = Objects.requireNonNull(FrameReplayScan.class.getResourceAsStream(path), path)) {
            return FrameScene.read(file);
        }
    }

    private static List<FrameCandidate> createCandidates() {
        return List.of(new CurrentCode("current"), new CurrentCode("control"));
    }

    private static List<String> timeScene(String name, FrameScene scene, List<FrameCandidate> candidates) {
        int count = candidates.size();
        for (FrameCandidate candidate : candidates) {
            requireRecorded(name, scene, candidate);
        }

        List<MeshSummary> meshes = scene.list().meshes();
        RenderList shorter = new RenderList(List.copyOf(meshes.subList(0, meshes.size() - 1)), scene.list().borders(),
                null);
        long[][][] writes = new long[count][TIMED_ROUNDS][];
        long[][][] sorts = new long[count][TIMED_ROUNDS][];
        for (int round = -WARM_UP_ROUNDS; round < TIMED_ROUNDS; round++) {
            for (int turn = 0; turn < count; turn++) {
                int at = Math.floorMod(round + turn, count);
                long[] sorted = timeSorts(scene, shorter, candidates.get(at));
                long[] written = timeWrites(scene, candidates.get(at));
                if (round >= 0) {
                    sorts[at][round] = sorted;
                    writes[at][round] = written;
                }
            }
        }

        List<String> rows = new ArrayList<>();
        for (int at = 0; at < count; at++) {
            FrameCandidate candidate = candidates.get(at);
            requireRecorded(name, scene, candidate);
            rows.add(row(name, candidate, "write", writes[at], writes[0]));
            rows.add(row(name, candidate, "sort", sorts[at], sorts[0]));
        }
        return rows;
    }

    private static long[] timeSorts(FrameScene scene, RenderList shorter, FrameCandidate candidate) {
        long[] nanos = new long[ROUND_SORTS];
        for (int sort = 0; sort < ROUND_SORTS; sort++) {
            RenderList list = sort % 2 == 0 ? shorter : scene.list();
            long started = System.nanoTime();
            candidate.sort(scene, list);
            nanos[sort] = System.nanoTime() - started;
        }
        return nanos;
    }

    private static long[] timeWrites(FrameScene scene, FrameCandidate candidate) {
        long[] nanos = new long[ROUND_FRAMES];
        for (int frame = 0; frame < ROUND_FRAMES; frame++) {
            long started = System.nanoTime();
            candidate.write(scene);
            nanos[frame] = System.nanoTime() - started;
        }
        return nanos;
    }

    private static void requireRecorded(String name, FrameScene scene, FrameCandidate candidate) {
        candidate.sort(scene, scene.list());
        candidate.write(scene);
        WrittenCommands written = candidate.read();
        assertNull(written.findDifference(scene.recorded()), () -> candidate.getName() + " at " + name);
    }

    private static String row(String name, FrameCandidate candidate, String step, long[][] rounds, long[][] current) {
        double[] ratios = new double[TIMED_ROUNDS];
        for (int round = 0; round < TIMED_ROUNDS; round++) {
            ratios[round] = median(rounds[round]) / median(current[round]);
        }
        Arrays.sort(ratios);
        long[] nanos = Arrays.stream(rounds).flatMapToLong(Arrays::stream).sorted().toArray();
        return String.format(Locale.ROOT,
                "scene=%s code=%s step=%s ratio=%.4f samples=%d p50_ms=%.4f low_ms=%.4f high_ms=%.4f", name,
                candidate.getName(), step, ratios[TIMED_ROUNDS / 2], nanos.length,
                median(nanos) / NANOS_PER_MILLI, nanos[0] / NANOS_PER_MILLI,
                nanos[nanos.length - 1] / NANOS_PER_MILLI);
    }

    private static double median(long[] nanos) {
        long[] sorted = nanos.clone();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        return (sorted[middle - 1] + sorted[middle]) / 2.0;
    }
}
