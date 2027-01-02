package com.eminus.render.far;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.handoff.NearBox;
import com.eminus.mesh.output.CellMesh;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.render.arena.ArenaAllocator;
import com.eminus.render.arena.MeshSlot;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.backend.DepthConvention;
import com.eminus.render.far.shadow.ShadowCasterVolume;
import com.eminus.render.tree.output.RenderList;

import it.unimi.dsi.fastutil.longs.Long2IntFunction;

import net.minecraft.core.Direction;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class DrawCommandsTest {
    private static final int CAPACITY = 4;
    private static final int LEVEL = 0;
    private static final int SEGMENT = 3;
    private static final int NO_COLORS = 0;
    private static final int NO_STREAM = 0;
    private static final int FAR_SEGMENT = 9;
    private static final int UP_QUAD_COUNT = 5;
    private static final int DOWN_QUAD_COUNT = 7;
    private static final int PIECES_BEFORE_UP = 40;
    private static final int UP_PIECE_COUNT = 90;
    private static final int[] NO_PIECES = new int[0];
    private static final int WATER_QUAD_COUNT = 2;
    private static final int WATER_START = 12;
    private static final int INDICES_PER_QUAD = 6;
    private static final int CORNERS_PER_QUAD = 4;
    private static final int INDEX_COUNT = 0;
    private static final int INSTANCE_COUNT = 1;
    private static final int FIRST_INDEX = 2;
    private static final int VERTEX_OFFSET = 3;
    private static final int FIRST_INSTANCE = 4;
    private static final int COMMAND_INTS = 5;
    private static final double FAR_ABOVE = 4096.0;
    private static final double FAR_BELOW = -4096.0;
    private static final double INSIDE = 16.0;
    private static final int BORDER_QUAD_COUNT = 3;
    private static final int EAST_BIT = 1 << Direction.EAST.get3DDataValue();
    private static final Long2IntFunction NO_BORDERS = key -> RenderList.NO_BORDER_FACES;
    private static final float WIDE = 1.0E6F;
    private static final float NARROW = 1.0F;
    private static final float AWAY = 1_000.0F;
    private static final double FAR_EAST_CAMERA = AWAY;
    private static final FrustumIntersection EVERYWHERE = xSlab(-WIDE, WIDE);
    private static final FrustumIntersection AROUND_THE_CAMERA = xSlab(-NARROW, NARROW);
    private static final FrustumIntersection FAR_EAST = xSlab(AWAY, AWAY + NARROW);
    private static final ShadowCasterVolume EVERY_CASTER = new ShadowCasterVolume();
    private static final int OCCLUSION_BLOCK = 16;
    private static final float SHRINK = 1.0E-6F;
    private static final float NEARER_THAN_EVERYTHING = -1.0F;
    private static final float FARTHER_THAN_EVERYTHING = 2.0F;
    private static final float RIGHT_ANGLE = (float) Math.toRadians(90.0);
    private static final float CAMERA_NEAR = 0.05F;
    private static final float CAMERA_FAR = 48_000.0F;
    private static final int NEAR_RADIUS_SECTIONS = 2;
    private static final int DISTANT_SECTION = 1_000;
    private static final int SOLID_UP_QUAD_COUNT = 3;
    private static final NearBox AROUND = NearBox.around(0, 0, NEAR_RADIUS_SECTIONS);
    private static final NearBox ELSEWHERE = NearBox.around(DISTANT_SECTION, DISTANT_SECTION, NEAR_RADIUS_SECTIONS);

    private final CellFrame frame = new CellFrame(0);
    private final DrawCommands commands = new DrawCommands(CAPACITY);
    private final long key = CellKey.pack(LEVEL, 0, 0, 0);
    private final long farKey = CellKey.pack(LEVEL, 4, 0, 0);

    @Test
    void aVisibleGroupBecomesOneCommandOverItsOwnQuadRange() {
        write(slots(slot(key, SEGMENT)), FAR_ABOVE);

        assertEquals(1, commands.getOpaqueCount());
        assertEquals(UP_QUAD_COUNT, commands.getQuadCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(COMMAND_INTS, written.remaining());
        assertEquals(UP_QUAD_COUNT * INDICES_PER_QUAD, written.get(INDEX_COUNT));
        assertEquals(1, written.get(INSTANCE_COUNT));
        assertEquals(0, written.get(FIRST_INDEX));
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + DOWN_QUAD_COUNT) * CORNERS_PER_QUAD,
                written.get(VERTEX_OFFSET));
        assertEquals(0, written.get(FIRST_INSTANCE));
    }

    @Test
    void aGroupFacingAwayFromTheCameraIsNotDrawn() {
        write(slots(slot(key, SEGMENT)), FAR_BELOW);

        assertEquals(1, commands.getOpaqueCount());
        assertEquals(DOWN_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void bothGroupsAreDrawnWhileTheCameraIsInsideTheCell() {
        write(slots(slot(key, SEGMENT)), INSIDE);

        assertEquals(2, commands.getOpaqueCount());
        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void aMeshTheArenaDoesNotHoldContributesNothing() {
        write(missing -> null, FAR_ABOVE);

        assertEquals(0, commands.getCount());
        assertEquals(0, commands.getQuadCount());
    }

    @Test
    void aTranslucentGroupIsLeftToItsOwnPass() {
        write(slots(water(key, SEGMENT)), INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void aTranslucentGroupBecomesOneCommandOverItsOwnQuadRange() {
        translucent(slots(water(key, SEGMENT)), mesh(key));

        assertEquals(0, commands.getOpaqueCount());
        assertEquals(1, commands.getTranslucentCount());
        assertEquals(WATER_QUAD_COUNT, commands.getQuadCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(WATER_QUAD_COUNT * INDICES_PER_QUAD, written.get(INDEX_COUNT));
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + WATER_START) * CORNERS_PER_QUAD,
                written.get(VERTEX_OFFSET));
    }

    @Test
    void theOpaqueCommandsKeepTheOrderTheyAreGivenIn() {
        MeshSlot near = slot(key, SEGMENT);
        MeshSlot far = slot(farKey, FAR_SEGMENT);

        commands.write(List.of(mesh(key), mesh(farKey)), List.of(), NO_BORDERS,
                wanted -> wanted == key ? near : wanted == farKey ? far : null, frame, EVERYWHERE, AROUND, null, INSIDE,
                FAR_ABOVE, INSIDE);

        assertEquals(2, commands.getOpaqueCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + DOWN_QUAD_COUNT) * CORNERS_PER_QUAD,
                written.get(VERTEX_OFFSET));
        assertEquals((FAR_SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + DOWN_QUAD_COUNT) * CORNERS_PER_QUAD,
                written.get(COMMAND_INTS + VERTEX_OFFSET));
    }

    @Test
    void theTranslucentCommandsKeepTheOrderTheyAreGivenIn() {
        MeshSlot near = water(key, SEGMENT);
        MeshSlot far = water(farKey, FAR_SEGMENT);

        translucent(wanted -> wanted == key ? near : wanted == farKey ? far : null, mesh(farKey), mesh(key));

        assertEquals(2, commands.getTranslucentCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals((FAR_SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + WATER_START) * CORNERS_PER_QUAD,
                written.get(VERTEX_OFFSET));
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + WATER_START) * CORNERS_PER_QUAD,
                written.get(COMMAND_INTS + VERTEX_OFFSET));
    }

    @Test
    void theTranslucentCommandsSitAfterTheOpaqueOnes() {
        MeshSlot held = both(key, SEGMENT);

        commands.write(List.of(mesh(key)), List.of(mesh(key)), NO_BORDERS, slots(held), frame, EVERYWHERE, AROUND, null,
                INSIDE, INSIDE, INSIDE);

        assertEquals(2, commands.getOpaqueCount());
        assertEquals(1, commands.getTranslucentCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(WATER_QUAD_COUNT * INDICES_PER_QUAD, written.get(2 * COMMAND_INTS + INDEX_COUNT));
    }

    @Test
    void aCellTheOcclusionTestHidesLosesItsOpaqueAndTranslucentCommands() {
        commands.write(List.of(mesh(key)), List.of(mesh(key)), NO_BORDERS, slots(both(key, SEGMENT)), frame,
                EVERYWHERE, AROUND, occlusion(NEARER_THAN_EVERYTHING), INSIDE, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void anOcclusionTestThatHidesNothingKeepsEveryCommand() {
        commands.write(List.of(mesh(key)), List.of(mesh(key)), NO_BORDERS, slots(both(key, SEGMENT)), frame,
                EVERYWHERE, AROUND, occlusion(FARTHER_THAN_EVERYTHING), INSIDE, INSIDE, INSIDE);

        assertEquals(2, commands.getOpaqueCount());
        assertEquals(1, commands.getTranslucentCount());
    }

    @Test
    void aMeshWithoutTranslucentQuadsAddsNoCommand() {
        translucent(slots(slot(key, SEGMENT)), mesh(key));

        assertEquals(0, commands.getCount());
    }

    @Test
    void aTranslucentMeshTheArenaDoesNotHoldContributesNothing() {
        translucent(missing -> null, mesh(key));

        assertEquals(0, commands.getCount());
    }

    @Test
    void aBorderGroupWithoutItsMarkIsNotDrawn() {
        commands.write(List.of(mesh(key)), List.of(), NO_BORDERS, slots(border(key, SEGMENT)), frame, EVERYWHERE,
                AROUND, null, INSIDE, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void aBorderGroupUnderItsMarkBecomesOneOpaqueCommandOverItsOwnQuadRange() {
        commands.write(List.of(mesh(key)), List.of(), wanted -> wanted == key ? EAST_BIT : RenderList.NO_BORDER_FACES,
                slots(border(key, SEGMENT)), frame, EVERYWHERE, AROUND, null, INSIDE, INSIDE, INSIDE);

        assertEquals(1, commands.getOpaqueCount());
        assertEquals(BORDER_QUAD_COUNT, commands.getQuadCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + WATER_START) * CORNERS_PER_QUAD,
                written.get(VERTEX_OFFSET));
    }

    @Test
    void aMarkedBorderGroupFacingAwayFromTheCameraIsNotDrawn() {
        commands.write(List.of(mesh(key)), List.of(), wanted -> EAST_BIT, slots(border(key, SEGMENT)), frame,
                EVERYWHERE, AROUND, null, FAR_BELOW, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void aMeshOutsideTheFrameFrustumAddsNoCommand() {
        commands.write(List.of(mesh(key)), List.of(mesh(key)), NO_BORDERS, slots(both(key, SEGMENT)), frame, FAR_EAST,
                AROUND, null, INSIDE, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void theFrameFrustumTestsTheCellFromTheCamera() {
        commands.write(List.of(mesh(key)), List.of(), NO_BORDERS, slots(slot(key, SEGMENT)), frame, AROUND_THE_CAMERA,
                AROUND, null, INSIDE, INSIDE, INSIDE);
        assertEquals(2, commands.getOpaqueCount());

        commands.write(List.of(mesh(key)), List.of(), NO_BORDERS, slots(slot(key, SEGMENT)), frame, AROUND_THE_CAMERA,
                AROUND, null, FAR_EAST_CAMERA, INSIDE, INSIDE);
        assertEquals(0, commands.getCount());
    }

    @Test
    void aShadowWriteDrawsTheGroupFacingAwayFromTheCamera() {
        shadow(slots(slot(key, SEGMENT)), List.of(), EVERYWHERE, EVERY_CASTER, INSIDE, FAR_BELOW);

        assertEquals(2, commands.getOpaqueCount());
        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void aShadowWriteKeepsTheTranslucentGroupOutOfTheOpaqueRange() {
        shadow(slots(both(key, SEGMENT)), List.of(), EVERYWHERE, EVERY_CASTER, INSIDE, INSIDE);

        assertEquals(0, commands.getTranslucentCount());
        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void aShadowWriteDrawsTheTranslucentListAfterTheOpaqueRange() {
        shadow(slots(both(key, SEGMENT)), List.of(mesh(key)), EVERYWHERE, EVERY_CASTER, INSIDE, INSIDE);

        assertEquals(2, commands.getOpaqueCount());
        assertEquals(1, commands.getTranslucentCount());
        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT + WATER_QUAD_COUNT, commands.getQuadCount());
        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(WATER_QUAD_COUNT * INDICES_PER_QUAD, written.get(2 * COMMAND_INTS + INDEX_COUNT));
        assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + WATER_START) * CORNERS_PER_QUAD,
                written.get(2 * COMMAND_INTS + VERTEX_OFFSET));
    }

    @Test
    void aShadowWriteKeepsABorderGroupWithoutItsMarkOut() {
        shadow(slots(border(key, SEGMENT)), List.of(), EVERYWHERE, EVERY_CASTER, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void aShadowWriteLeavesAMeshOutsideItsFrustumOut() {
        shadow(slots(both(key, SEGMENT)), List.of(mesh(key)), FAR_EAST, EVERY_CASTER, INSIDE, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void aShadowWriteKeepsAMeshWhoseLightFallsIntoView() {
        shadow(slots(both(key, SEGMENT)), List.of(mesh(key)), EVERYWHERE, casters(-1.0F), FAR_EAST_CAMERA, INSIDE);

        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT + WATER_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void aShadowWriteLeavesAMeshWhoseLightNeverReachesTheViewOut() {
        shadow(slots(both(key, SEGMENT)), List.of(mesh(key)), EVERYWHERE, casters(1.0F), FAR_EAST_CAMERA, INSIDE);

        assertEquals(0, commands.getCount());
    }

    @Test
    void theSolidRunOfAMeshOutsideTheNearBoxComesFirstAndTheRestFollows() {
        write(slots(solidUp(key, SEGMENT)), ELSEWHERE, FAR_ABOVE);

        assertEquals(1, commands.getSolidCount());
        assertEquals(2, commands.getOpaqueCount());
        assertEquals(UP_QUAD_COUNT, commands.getQuadCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        int upStart = SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + DOWN_QUAD_COUNT;
        assertEquals(SOLID_UP_QUAD_COUNT * INDICES_PER_QUAD, written.get(INDEX_COUNT));
        assertEquals(upStart * CORNERS_PER_QUAD, written.get(VERTEX_OFFSET));
        assertEquals((UP_QUAD_COUNT - SOLID_UP_QUAD_COUNT) * INDICES_PER_QUAD, written.get(COMMAND_INTS + INDEX_COUNT));
        assertEquals((upStart + SOLID_UP_QUAD_COUNT) * CORNERS_PER_QUAD, written.get(COMMAND_INTS + VERTEX_OFFSET));
    }

    @Test
    void aMeshMeetingTheNearBoxDrawsItsSolidQuadsWithTheRest() {
        write(slots(solidUp(key, SEGMENT)), AROUND, FAR_ABOVE);

        assertEquals(0, commands.getSolidCount());
        assertEquals(1, commands.getOpaqueCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(UP_QUAD_COUNT * INDICES_PER_QUAD, written.get(INDEX_COUNT));
    }

    @Test
    void theSolidRangeKeepsTheMeshOrderAheadOfEveryRestCommand() {
        MeshSlot near = solidUp(key, SEGMENT);
        MeshSlot far = solidUp(farKey, FAR_SEGMENT);

        commands.write(List.of(mesh(key), mesh(farKey)), List.of(), NO_BORDERS,
                wanted -> wanted == key ? near : wanted == farKey ? far : null, frame, EVERYWHERE, ELSEWHERE, null,
                INSIDE, FAR_ABOVE, INSIDE);

        assertEquals(2, commands.getSolidCount());
        assertEquals(4, commands.getOpaqueCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        int[] firstQuads = {SEGMENT, FAR_SEGMENT, SEGMENT, FAR_SEGMENT};
        int[] skipped = {0, 0, SOLID_UP_QUAD_COUNT, SOLID_UP_QUAD_COUNT};
        for (int command = 0; command < firstQuads.length; command++) {
            int firstQuad = firstQuads[command] * ArenaAllocator.QUADS_PER_SEGMENT + DOWN_QUAD_COUNT + skipped[command];
            assertEquals(firstQuad * CORNERS_PER_QUAD, written.get(command * COMMAND_INTS + VERTEX_OFFSET));
        }
    }

    @Test
    void aWhollySolidGroupLeavesNoRestCommand() {
        MeshSlot slot = solidUp(key, SEGMENT);
        slot.groupSolid()[Direction.UP.get3DDataValue()] = UP_QUAD_COUNT;

        write(slots(slot), ELSEWHERE, FAR_ABOVE);

        assertEquals(1, commands.getSolidCount());
        assertEquals(1, commands.getOpaqueCount());
    }

    @Test
    void aShadowWriteDrawsSolidQuadsWithTheRest() {
        shadow(slots(solidUp(key, SEGMENT)), List.of(), EVERYWHERE, EVERY_CASTER, INSIDE, FAR_ABOVE);

        assertEquals(0, commands.getSolidCount());
        assertEquals(UP_QUAD_COUNT + DOWN_QUAD_COUNT, commands.getQuadCount());
    }

    @Test
    void aShadowWriteInPiecesCountsVoxelFacesFromTheMeshsFirstQuad() {
        int[] groupStart = new int[QuadGroups.COUNT];
        int[] groupCount = new int[QuadGroups.COUNT];
        int[] pieceStart = new int[QuadGroups.COUNT];
        int[] pieceCount = new int[QuadGroups.COUNT];
        int up = Direction.UP.get3DDataValue();
        groupStart[up] = DOWN_QUAD_COUNT;
        groupCount[up] = UP_QUAD_COUNT;
        pieceStart[up] = PIECES_BEFORE_UP;
        pieceCount[up] = UP_PIECE_COUNT;
        MeshSlot slot = new MeshSlot(key, SEGMENT, DOWN_QUAD_COUNT + UP_QUAD_COUNT, NO_STREAM, NO_COLORS, groupStart,
                groupCount, new int[QuadGroups.COUNT], pieceStart, pieceCount, NO_PIECES);

        commands.writeShadow(List.of(mesh(key)), List.of(), NO_BORDERS, slots(slot), frame, EVERYWHERE,
                EVERY_CASTER, true, INSIDE, FAR_ABOVE, INSIDE);

        IntBuffer written = commands.buffer().asIntBuffer();
        assertEquals(1, commands.getOpaqueCount());
        assertEquals(UP_PIECE_COUNT * INDICES_PER_QUAD, written.get(INDEX_COUNT));
        assertEquals(PIECES_BEFORE_UP * DrawCommands.VERTICES_PER_QUAD, written.get(VERTEX_OFFSET));
        assertEquals(slot.getBaseQuad(), written.get(FIRST_INSTANCE));
        assertEquals(UP_PIECE_COUNT * INDICES_PER_QUAD, commands.getLargestIndexCount());
    }

    private void shadow(MeshSlots slots, List<MeshSummary> translucent, FrustumIntersection frustum,
            ShadowCasterVolume casters, double cameraX, double cameraY) {
        commands.writeShadow(List.of(mesh(key)), translucent, NO_BORDERS, slots, frame, frustum, casters, false,
                cameraX, cameraY, INSIDE);
    }

    private static ShadowCasterVolume casters(float lookX) {
        Matrix4f viewProjection = new Matrix4f().perspective(RIGHT_ANGLE, 1.0F, CAMERA_NEAR, CAMERA_FAR)
                .lookAlong(lookX, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F);
        return new ShadowCasterVolume().set(viewProjection, new Vector3f(0.0F, -1.0F, 0.0F));
    }

    @Test
    void aWritePastTheCapacityGrowsTheBufferAndKeepsEveryCommand() {
        int[] groupStart = new int[QuadGroups.COUNT];
        int[] groupCount = new int[QuadGroups.COUNT];
        for (int group = 0; group < QuadGroups.DIRECTIONAL_COUNT; group++) {
            groupStart[group] = group * UP_QUAD_COUNT;
            groupCount[group] = UP_QUAD_COUNT;
        }

        write(slots(new MeshSlot(key, SEGMENT, QuadGroups.DIRECTIONAL_COUNT * UP_QUAD_COUNT, NO_STREAM, NO_COLORS,
                groupStart, groupCount, new int[QuadGroups.COUNT], groupStart, groupCount, NO_PIECES)), INSIDE);

        assertEquals(QuadGroups.DIRECTIONAL_COUNT, commands.getOpaqueCount());

        IntBuffer written = commands.buffer().asIntBuffer();
        for (int group = 0; group < QuadGroups.DIRECTIONAL_COUNT; group++) {
            assertEquals((SEGMENT * ArenaAllocator.QUADS_PER_SEGMENT + group * UP_QUAD_COUNT) * CORNERS_PER_QUAD,
                    written.get(group * COMMAND_INTS + VERTEX_OFFSET));
        }
    }

    private void write(MeshSlots slots, double cameraY) {
        write(slots, AROUND, cameraY);
    }

    private void write(MeshSlots slots, NearBox near, double cameraY) {
        commands.write(List.of(mesh(key)), List.of(), NO_BORDERS, slots, frame, EVERYWHERE, near, null, INSIDE,
                cameraY, INSIDE);
    }

    private void translucent(MeshSlots slots, MeshSummary... ordered) {
        commands.write(List.of(), List.of(ordered), NO_BORDERS, slots, frame, EVERYWHERE, AROUND, null, INSIDE, INSIDE,
                INSIDE);
    }

    private static OcclusionTest occlusion(float texel) {
        OcclusionTest test = new OcclusionTest(DepthConvention.of(true, false), OCCLUSION_BLOCK);
        ByteBuffer bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.nativeOrder()).putFloat(texel);
        test.load(bytes.flip(), 1, 1, OCCLUSION_BLOCK, OCCLUSION_BLOCK, 0, new Matrix4f().scaling(SHRINK), 0.0,
                0.0, 0.0, 0L);
        return test;
    }

    private static MeshSlots slots(MeshSlot held) {
        return wanted -> wanted == held.key() ? held : null;
    }

    private static MeshSlot slot(long key, int segment) {
        int[] groupStart = new int[QuadGroups.COUNT];
        int[] groupCount = new int[QuadGroups.COUNT];
        groupCount[Direction.DOWN.get3DDataValue()] = DOWN_QUAD_COUNT;
        groupStart[Direction.UP.get3DDataValue()] = DOWN_QUAD_COUNT;
        groupCount[Direction.UP.get3DDataValue()] = UP_QUAD_COUNT;
        return new MeshSlot(key, segment, DOWN_QUAD_COUNT + UP_QUAD_COUNT, NO_STREAM, NO_COLORS, groupStart, groupCount,
                new int[QuadGroups.COUNT], groupStart, groupCount, NO_PIECES);
    }

    private static MeshSlot solidUp(long key, int segment) {
        MeshSlot slot = slot(key, segment);
        slot.groupSolid()[Direction.UP.get3DDataValue()] = SOLID_UP_QUAD_COUNT;
        return slot;
    }

    private static MeshSlot water(long key, int segment) {
        int[] groupStart = new int[QuadGroups.COUNT];
        int[] groupCount = new int[QuadGroups.COUNT];
        groupStart[QuadGroups.TRANSLUCENT] = WATER_START;
        groupCount[QuadGroups.TRANSLUCENT] = WATER_QUAD_COUNT;
        return new MeshSlot(key, segment, WATER_START + WATER_QUAD_COUNT, NO_STREAM, NO_COLORS, groupStart, groupCount,
                new int[QuadGroups.COUNT], groupStart, groupCount, NO_PIECES);
    }

    private static MeshSlot border(long key, int segment) {
        int[] groupStart = new int[QuadGroups.COUNT];
        int[] groupCount = new int[QuadGroups.COUNT];
        groupStart[QuadGroups.border(Direction.EAST)] = WATER_START;
        groupCount[QuadGroups.border(Direction.EAST)] = BORDER_QUAD_COUNT;
        return new MeshSlot(key, segment, WATER_START + BORDER_QUAD_COUNT, NO_STREAM, NO_COLORS, groupStart, groupCount,
                new int[QuadGroups.COUNT], groupStart, groupCount, NO_PIECES);
    }

    private static MeshSlot both(long key, int segment) {
        MeshSlot opaque = slot(key, segment);
        int[] groupStart = opaque.groupStart().clone();
        int[] groupCount = opaque.groupCount().clone();
        groupStart[QuadGroups.TRANSLUCENT] = WATER_START;
        groupCount[QuadGroups.TRANSLUCENT] = WATER_QUAD_COUNT;
        return new MeshSlot(key, segment, WATER_START + WATER_QUAD_COUNT, NO_STREAM, NO_COLORS, groupStart, groupCount,
                new int[QuadGroups.COUNT], groupStart, groupCount, NO_PIECES);
    }

    private static MeshSummary mesh(long key) {
        return CellMesh.empty(key).summary();
    }

    private static FrustumIntersection xSlab(float minX, float maxX) {
        return new FrustumIntersection(new Matrix4f().setOrtho(minX, maxX, -WIDE, WIDE, -WIDE, WIDE));
    }
}
