package com.eminus.cell.state;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.eminus.VanillaBootstrap;
import com.eminus.cell.DetailLevel;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LevelOpacityTest {
    private static final int SEE_THROUGH_DAMPENING = 1;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaBootstrap.ensure();
    }

    private final StateTable states = new StateTable(new Dictionary<>((id, value) -> { }));
    private final BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();

    @Test
    void seeThroughLeavesOpenOnlyTheFinestLevel() {
        LevelOpacity opacity = LevelOpacity.of(states, true);
        int id = states.idOf(leaves);

        assertEquals(SEE_THROUGH_DAMPENING, opacity.getOpacity(DetailLevel.MIN).getOpacity(id));
        assertEquals(StateTable.FULL_OPACITY, opacity.getOpacity(DetailLevel.MIN + 1).getOpacity(id));
        assertEquals(StateTable.FULL_OPACITY, opacity.getOpacity(DetailLevel.MAX).getOpacity(id));
    }

    @Test
    void opaqueLeavesStayPinnedOnEveryLevel() {
        LevelOpacity opacity = LevelOpacity.of(states, false);
        int id = states.idOf(leaves);

        for (int level = DetailLevel.MIN; level <= DetailLevel.MAX; level++) {
            assertEquals(StateTable.FULL_OPACITY, opacity.getOpacity(level).getOpacity(id));
        }
    }
}
