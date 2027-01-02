package com.eminus.render.far.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import com.eminus.cell.CellKey;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.render.arena.ArenaAllocator;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class FrameReplayTest {
    private static final long LISTED_KEY = CellKey.pack(0, 0, 0, 0);
    private static final long UNLISTED_KEY = CellKey.pack(0, 4, 0, 0);
    private static final int SEGMENT = 3;
    private static final int UP_START = 7;
    private static final int UP_COUNT = 5;
    private static final int UP_SOLID = 3;
    private static final int WATER_START = 12;
    private static final int WATER_COUNT = 2;
    private static final int COMMAND_INTS = 5;
    private static final int BASE_QUAD = SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT;
    private static final int[] COMMANDS = {
            UP_SOLID * 6, 1, 0, (BASE_QUAD + UP_START) * 4, 0,
            (UP_COUNT - UP_SOLID) * 6, 1, 0, (BASE_QUAD + UP_START + UP_SOLID) * 4, 0,
            WATER_COUNT * 6, 1, 0, (BASE_QUAD + WATER_START) * 4, 0};
    private static final double ABOVE = 4096.0;
    private static final int DISTANT_BLOCK = 100_000;
    private static final float[] EVERYTHING_IN_VIEW = {
            1.0E-6F, 0, 0, 0, 0, 1.0E-6F, 0, 0, 0, 0, 1.0E-6F, 0, 0, 0, 0, 1};
    private static final float NOTHING_DRAWN = 1.0F;

    @Test
    void theCurrentCodeWritesTheRecordedCommands() throws IOException {
        FrameScene scene = read(FrameScene.FORMAT_VERSION, COMMANDS);

        assertEquals(1, scene.list().meshes().size());
        assertEquals(2, scene.held().size());
        assertNull(replay(scene).findDifference(scene.recorded()));
    }

    @Test
    void oneChangedCommandFailsTheComparisonAndIsNamed() throws IOException {
        int[] changed = COMMANDS.clone();
        changed[COMMAND_INTS] += 6;
        FrameScene scene = read(FrameScene.FORMAT_VERSION, changed);

        String difference = replay(scene).findDifference(scene.recorded());

        assertNotNull(difference);
        assertTrue(difference.startsWith("command 1 of 3"), difference);
    }

    @Test
    void aSnapshotOfAnotherFormatIsRefused() {
        assertThrows(IOException.class, () -> read(FrameScene.FORMAT_VERSION + 1, COMMANDS));
    }

    private static WrittenCommands replay(FrameScene scene) {
        CurrentCode current = new CurrentCode("current");
        current.sort(scene, scene.list());
        current.write(scene);
        return current.read();
    }

    private static FrameScene read(int version, int[] commands) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(FrameScene.MAGIC);
            out.writeInt(version);
            out.writeInt(0);
            writeEye(out);
            writeFloats(out, EVERYTHING_IN_VIEW);
            writeInts(out, DISTANT_BLOCK, DISTANT_BLOCK, DISTANT_BLOCK + 1, DISTANT_BLOCK + 1);
            out.writeBoolean(true);
            out.writeBoolean(false);
            writeInts(out, 16, 1, 1, 16, 16, 0);
            writeEye(out);
            writeFloats(out, EVERYTHING_IN_VIEW);
            out.writeFloat(NOTHING_DRAWN);
            out.writeInt(1);
            out.writeLong(LISTED_KEY);
            writeInts(out, WATER_START + WATER_COUNT, WATER_COUNT, 0);
            out.writeInt(2);
            out.writeLong(UNLISTED_KEY);
            out.writeBoolean(false);
            out.writeLong(LISTED_KEY);
            out.writeBoolean(true);
            writeInts(out, SEGMENT, WATER_START + WATER_COUNT, 0, 0);
            writeInts(out, groups(UP_START, WATER_START));
            writeInts(out, groups(UP_COUNT, WATER_COUNT));
            writeInts(out, groups(UP_SOLID, 0));
            writeInts(out, 2, 1, 1, commands.length);
            writeInts(out, commands);
        }
        return FrameScene.read(new ByteArrayInputStream(bytes.toByteArray()));
    }

    private static int[] groups(int up, int translucent) {
        int[] groups = new int[QuadGroups.COUNT];
        groups[Direction.UP.get3DDataValue()] = up;
        groups[QuadGroups.TRANSLUCENT] = translucent;
        return groups;
    }

    private static void writeEye(DataOutputStream out) throws IOException {
        out.writeDouble(0.0);
        out.writeDouble(ABOVE);
        out.writeDouble(0.0);
    }

    private static void writeInts(DataOutputStream out, int... values) throws IOException {
        for (int value : values) {
            out.writeInt(value);
        }
    }

    private static void writeFloats(DataOutputStream out, float[] values) throws IOException {
        for (float value : values) {
            out.writeFloat(value);
        }
    }
}
