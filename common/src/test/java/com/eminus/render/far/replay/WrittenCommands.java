package com.eminus.render.far.replay;

import java.nio.ByteOrder;
import java.util.Arrays;

import com.eminus.gpu.pass.Pass;
import com.eminus.render.far.DrawCommands;

import org.jspecify.annotations.Nullable;

@SuppressWarnings("ArrayRecordComponent")
public record WrittenCommands(int opaqueCount, int solidCount, int translucentCount, int[] words) {
    public static WrittenCommands of(DrawCommands commands) {
        int[] words = new int[commands.getCount() * Pass.INDEXED_INDIRECT_INTS];
        commands.buffer().order(ByteOrder.nativeOrder()).asIntBuffer().get(words);
        return new WrittenCommands(commands.getOpaqueCount(), commands.getSolidCount(),
                commands.getTranslucentCount(), words);
    }

    public int getCount() {
        return opaqueCount + translucentCount;
    }

    public @Nullable String findDifference(WrittenCommands other) {
        if (opaqueCount != other.opaqueCount || solidCount != other.solidCount
                || translucentCount != other.translucentCount) {
            return "counts " + counts() + " against " + other.counts();
        }

        int word = Arrays.mismatch(words, other.words);
        if (word < 0) {
            return null;
        }

        int command = word / Pass.INDEXED_INDIRECT_INTS;
        return "command " + command + " of " + getCount() + ": " + command(command) + " against "
                + other.command(command);
    }

    private String counts() {
        return "opaque=" + opaqueCount + " solid=" + solidCount + " translucent=" + translucentCount;
    }

    private String command(int command) {
        int first = command * Pass.INDEXED_INDIRECT_INTS;
        return Arrays.toString(Arrays.copyOfRange(words, first, first + Pass.INDEXED_INDIRECT_INTS));
    }
}
