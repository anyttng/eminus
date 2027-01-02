package com.eminus.render.tree.walk;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eminus.cell.CellFrame;
import com.eminus.cell.DetailLevel;
import com.eminus.handoff.DrawnReach;
import com.eminus.handoff.NearField;

import org.junit.jupiter.api.Test;

class ArrivalFrontTest {
    private static final CellFrame FRAME = new CellFrame(0);
    private static final double EYE_X = 16.0;
    private static final double EYE_Z = 16.0;
    private static final int EYE_SECTION = 1;
    private static final int CAMERA_SECTION_Y = 4;
    private static final int HIGH_CAMERA_SECTION_Y = 20;
    private static final int RENDER_DISTANCE_CHUNKS = 8;
    private static final int HELD_RADIUS_CHUNKS = RENDER_DISTANCE_CHUNKS + 1;
    private static final double NEAR_LIMIT_BLOCKS = 10_000.0;
    private static final int GROUND_Y = 64;
    private static final int PAST_THE_NEAR_FIELD_X = 256;
    private static final int MISSING_CHUNK_X = 1;
    private static final int MISSING_CHUNK_Z = 0;
    private static final boolean IN_VIEW = true;
    private static final boolean IS_ARRIVING = false;

    private final long underPlayer = FRAME.keyAt(DetailLevel.MIN, 0, GROUND_Y, 0);
    private final long pastTheNearField = FRAME.keyAt(DetailLevel.MIN, PAST_THE_NEAR_FIELD_X, GROUND_Y, 0);

    @Test
    void aCellPastAWaitingPlaceIsHeldWhenNothingIsKnownOfTheNearField() {
        assertTrue(isHeldBehindTheWaitingPlace(NearField.NONE));
    }

    @Test
    void aCellPastAWaitingPlaceTheGameDrawsIsListed() {
        assertFalse(isHeldBehindTheWaitingPlace(nearField(CAMERA_SECTION_Y, (chunkX, chunkZ) -> true)));
    }

    @Test
    void aCellPastAWaitingPlaceWithAChunkTheClientLacksIsHeld() {
        NearField field = nearField(CAMERA_SECTION_Y,
                (chunkX, chunkZ) -> chunkX != MISSING_CHUNK_X || chunkZ != MISSING_CHUNK_Z);

        assertTrue(isHeldBehindTheWaitingPlace(field));
    }

    @Test
    void aCellPastAWaitingPlaceUnderTheVerticalReachIsHeld() {
        assertTrue(isHeldBehindTheWaitingPlace(nearField(HIGH_CAMERA_SECTION_Y, (chunkX, chunkZ) -> true)));
    }

    private boolean isHeldBehindTheWaitingPlace(NearField field) {
        ArrivalFront front = new ArrivalFront();
        front.begin(EYE_X, EYE_Z, NEAR_LIMIT_BLOCKS, field, FRAME);
        front.waiting(underPlayer, null, IS_ARRIVING);
        return front.isHeldBack(pastTheNearField, IN_VIEW);
    }

    private static NearField nearField(int cameraSectionY, NearField.ChunkQuery held) {
        return NearField.of(EYE_SECTION, EYE_SECTION, HELD_RADIUS_CHUNKS, held,
                new DrawnReach.ViewDistance(EYE_SECTION, cameraSectionY, EYE_SECTION, RENDER_DISTANCE_CHUNKS));
    }
}
