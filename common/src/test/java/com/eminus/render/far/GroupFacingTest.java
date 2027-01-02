package com.eminus.render.far;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.mesh.quad.QuadGroups;

import net.minecraft.core.Direction;

import org.junit.jupiter.api.Test;

class GroupFacingTest {
    private static final float MIN = 64.0F;
    private static final float MAX = 96.0F;
    private static final double BELOW = 32.0;
    private static final double INSIDE = 80.0;
    private static final double ABOVE = 128.0;

    private final float[] bounds = {MIN, MIN, MIN, MAX, MAX, MAX};

    @Test
    void anUpwardGroupIsDroppedFromBelowTheCell() {
        assertFalse(GroupFacing.isVisible(Direction.UP.get3DDataValue(), bounds, INSIDE, BELOW, INSIDE));
    }

    @Test
    void anUpwardGroupIsKeptFromAboveTheCell() {
        assertTrue(GroupFacing.isVisible(Direction.UP.get3DDataValue(), bounds, INSIDE, ABOVE, INSIDE));
    }

    @Test
    void aDownwardGroupIsDroppedFromAboveTheCell() {
        assertFalse(GroupFacing.isVisible(Direction.DOWN.get3DDataValue(), bounds, INSIDE, ABOVE, INSIDE));
    }

    @Test
    void bothGroupsOfAnAxisAreKeptWhileTheCameraIsInsideTheCell() {
        assertTrue(GroupFacing.isVisible(Direction.EAST.get3DDataValue(), bounds, INSIDE, INSIDE, INSIDE));
        assertTrue(GroupFacing.isVisible(Direction.WEST.get3DDataValue(), bounds, INSIDE, INSIDE, INSIDE));
    }

    @Test
    void everyDirectionalGroupIsDroppedOnItsOwnAxisAlone() {
        assertFalse(GroupFacing.isVisible(Direction.NORTH.get3DDataValue(), bounds, BELOW, BELOW, ABOVE));
        assertTrue(GroupFacing.isVisible(Direction.SOUTH.get3DDataValue(), bounds, BELOW, BELOW, ABOVE));
    }

    @Test
    void theDoubleSidedGroupIsNeverDropped() {
        assertTrue(GroupFacing.isVisible(QuadGroups.DOUBLE_SIDED, bounds, BELOW, BELOW, BELOW));
        assertTrue(GroupFacing.isVisible(QuadGroups.DOUBLE_SIDED, bounds, ABOVE, ABOVE, ABOVE));
    }
}
