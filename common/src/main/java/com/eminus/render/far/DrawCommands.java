package com.eminus.render.far;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;

import com.eminus.cell.CellFrame;
import com.eminus.cell.CellKey;
import com.eminus.cell.DetailLevel;
import com.eminus.gpu.pass.Pass;
import com.eminus.handoff.NearBox;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.mesh.quad.QuadGroups;
import com.eminus.render.arena.MeshSlot;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.far.shadow.ShadowCasterVolume;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntFunction;

import org.joml.FrustumIntersection;
import org.jspecify.annotations.Nullable;

public final class DrawCommands {
    public static final int VERTICES_PER_QUAD = 4;
    public static final int INDICES_PER_QUAD = 6;

    private static final int ONE_INSTANCE = 1;
    private static final int FIRST_INDEX = 0;
    private static final int FIRST_INSTANCE = 0;
    private static final int GROWTH = 2;
    private static final int REST_WORDS = 2;

    private final float[] bounds = new float[MeshSlot.BOUNDS];
    private final float[] relative = new float[MeshSlot.BOUNDS];

    private int capacity;
    private ByteBuffer bytes;
    private IntBuffer commands;
    private final IntArrayList rest = new IntArrayList();

    private int opaqueCount;
    private int solidCount;
    private int translucentCount;
    private int quadCount;
    private int largestQuadCount;

    public DrawCommands(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("An indirect buffer of " + capacity + " commands draws nothing.");
        }

        allocate(capacity);
    }

    public int getCapacity() {
        return capacity;
    }

    public int getOpaqueCount() {
        return opaqueCount;
    }

    public int getSolidCount() {
        return solidCount;
    }

    public int getTranslucentCount() {
        return translucentCount;
    }

    public int getCount() {
        return opaqueCount + translucentCount;
    }

    public int getQuadCount() {
        return quadCount;
    }

    public int getLargestIndexCount() {
        return largestQuadCount * INDICES_PER_QUAD;
    }

    public ByteBuffer buffer() {
        return bytes.clear().limit(getCount() * Pass.INDEXED_INDIRECT_BYTES);
    }

    public void write(List<MeshSummary> opaque, List<MeshSummary> translucent, Long2IntFunction borderFaces,
            MeshSlots slots, CellFrame frame, FrustumIntersection frustum, NearBox near,
            @Nullable OcclusionTest occlusion, double cameraX, double cameraY, double cameraZ) {
        writeOpaque(opaque, borderFaces, slots, frame, frustum, null, near, occlusion, true, cameraX, cameraY,
                cameraZ);
        writeTranslucent(translucent, slots, frame, frustum, null, occlusion, cameraX, cameraY, cameraZ);
    }

    public void writeShadow(List<MeshSummary> opaque, List<MeshSummary> translucent, Long2IntFunction borderFaces,
            MeshSlots slots, CellFrame frame, FrustumIntersection frustum, ShadowCasterVolume casters,
            boolean hasPieces, double cameraX, double cameraY, double cameraZ) {
        if (!hasPieces) {
            writeOpaque(opaque, borderFaces, slots, frame, frustum, casters, null, null, false, cameraX, cameraY,
                    cameraZ);
            writeTranslucent(translucent, slots, frame, frustum, casters, null, cameraX, cameraY, cameraZ);
            return;
        }

        clear();
        for (MeshSummary mesh : opaque) {
            MeshSlot slot = slots.getSlot(mesh.key());
            if (slot != null && isInView(slot, frame, frustum, cameraX, cameraY, cameraZ) && canCast(casters)) {
                writePieceGroups(slot, borderFaces.get(mesh.key()));
            }
        }
        solidCount = 0;
        for (MeshSummary mesh : translucent) {
            MeshSlot slot = slots.getSlot(mesh.key());
            if (slot != null && slot.getGroupCount(QuadGroups.TRANSLUCENT) > 0
                    && isInView(slot, frame, frustum, cameraX, cameraY, cameraZ) && canCast(casters)) {
                putPieces(slot, QuadGroups.TRANSLUCENT);
                translucentCount++;
            }
        }
    }

    private void writePieceGroups(MeshSlot slot, int borderFaces) {
        for (int group = 0; group < QuadGroups.COUNT; group++) {
            if (group == QuadGroups.TRANSLUCENT || slot.getGroupCount(group) == 0
                    || (QuadGroups.isBorder(group) && (borderFaces & 1 << QuadGroups.direction(group)) == 0)) {
                continue;
            }

            putPieces(slot, group);
            opaqueCount++;
        }
    }

    private void putPieces(MeshSlot slot, int group) {
        put(slot.getPieceCount(group), slot.getPieceStart(group), slot.getBaseQuad());
    }

    private void writeTranslucent(List<MeshSummary> translucent, MeshSlots slots, CellFrame frame,
            FrustumIntersection frustum, @Nullable ShadowCasterVolume casters, @Nullable OcclusionTest occlusion,
            double cameraX, double cameraY, double cameraZ) {
        for (MeshSummary mesh : translucent) {
            MeshSlot slot = slots.getSlot(mesh.key());
            if (slot != null && slot.getGroupCount(QuadGroups.TRANSLUCENT) > 0
                    && isInView(slot, frame, frustum, cameraX, cameraY, cameraZ)
                    && (casters == null || canCast(casters)) && (occlusion == null || !occlusion.isHidden(bounds))) {
                put(slot.getBaseQuad() + slot.getGroupStart(QuadGroups.TRANSLUCENT),
                        slot.getGroupCount(QuadGroups.TRANSLUCENT));
                translucentCount++;
            }
        }
    }

    private void writeOpaque(List<MeshSummary> opaque, Long2IntFunction borderFaces, MeshSlots slots,
            CellFrame frame, FrustumIntersection frustum, @Nullable ShadowCasterVolume casters,
            @Nullable NearBox near, @Nullable OcclusionTest occlusion, boolean shouldCullFacing, double cameraX, double cameraY,
            double cameraZ) {
        clear();
        for (MeshSummary mesh : opaque) {
            MeshSlot slot = slots.getSlot(mesh.key());
            if (slot != null && isInView(slot, frame, frustum, cameraX, cameraY, cameraZ)
                    && (casters == null || canCast(casters)) && (occlusion == null || !occlusion.isHidden(bounds))) {
                writeGroups(slot, borderFaces.get(mesh.key()), near != null && isOutsideNear(slot.key(), near), shouldCullFacing,
                        cameraX, cameraY, cameraZ);
            }
        }

        solidCount = opaqueCount;
        appendRest();
    }

    private void clear() {
        commands.clear();
        rest.clear();
        opaqueCount = 0;
        translucentCount = 0;
        quadCount = 0;
        largestQuadCount = 0;
    }

    private void appendRest() {
        for (int index = 0; index < rest.size(); index += REST_WORDS) {
            put(rest.getInt(index), rest.getInt(index + 1));
            opaqueCount++;
        }
    }

    private static boolean isOutsideNear(long key, NearBox near) {
        return !near.isMeeting(CellFrame.originXOf(key), CellFrame.originZOf(key),
                DetailLevel.blocksPerCell(CellKey.level(key)));
    }

    private boolean isInView(MeshSlot slot, CellFrame frame, FrustumIntersection frustum, double cameraX,
            double cameraY, double cameraZ) {
        slot.bounds(frame, bounds);
        relative[MeshSlot.MIN_X] = (float) (bounds[MeshSlot.MIN_X] - cameraX);
        relative[MeshSlot.MIN_Y] = (float) (bounds[MeshSlot.MIN_Y] - cameraY);
        relative[MeshSlot.MIN_Z] = (float) (bounds[MeshSlot.MIN_Z] - cameraZ);
        relative[MeshSlot.MAX_X] = (float) (bounds[MeshSlot.MAX_X] - cameraX);
        relative[MeshSlot.MAX_Y] = (float) (bounds[MeshSlot.MAX_Y] - cameraY);
        relative[MeshSlot.MAX_Z] = (float) (bounds[MeshSlot.MAX_Z] - cameraZ);
        return frustum.testAab(relative[MeshSlot.MIN_X], relative[MeshSlot.MIN_Y], relative[MeshSlot.MIN_Z],
                relative[MeshSlot.MAX_X], relative[MeshSlot.MAX_Y], relative[MeshSlot.MAX_Z]);
    }

    private boolean canCast(ShadowCasterVolume casters) {
        return casters.canCast(relative[MeshSlot.MIN_X], relative[MeshSlot.MIN_Y], relative[MeshSlot.MIN_Z],
                relative[MeshSlot.MAX_X], relative[MeshSlot.MAX_Y], relative[MeshSlot.MAX_Z]);
    }

    private void writeGroups(MeshSlot slot, int borderFaces, boolean isOutsideNear, boolean shouldCullFacing, double cameraX,
            double cameraY, double cameraZ) {
        for (int group = 0; group < QuadGroups.COUNT; group++) {
            if (group == QuadGroups.TRANSLUCENT
                    || (QuadGroups.isBorder(group) && (borderFaces & 1 << QuadGroups.direction(group)) == 0)
                    || slot.getGroupCount(group) == 0
                    || (shouldCullFacing && !GroupFacing.isVisible(group, bounds, cameraX, cameraY, cameraZ))) {
                continue;
            }

            int first = slot.getBaseQuad() + slot.getGroupStart(group);
            int count = slot.getGroupCount(group);
            int solid = isOutsideNear ? slot.getGroupSolid(group) : 0;
            if (solid > 0) {
                put(first, solid);
                opaqueCount++;
            }

            if (count > solid) {
                rest.add(first + solid);
                rest.add(count - solid);
            }
        }
    }

    private void put(int firstQuad, int quadCount) {
        put(quadCount, firstQuad, FIRST_INSTANCE);
    }

    private void put(int quadCount, int firstQuad, int baseInstance) {
        if (getCount() == capacity) {
            grow();
        }

        commands.put(quadCount * INDICES_PER_QUAD)
                .put(ONE_INSTANCE)
                .put(FIRST_INDEX)
                .put(firstQuad * VERTICES_PER_QUAD)
                .put(baseInstance);
        this.quadCount += quadCount;
        largestQuadCount = Math.max(largestQuadCount, quadCount);
    }

    private void grow() {
        ByteBuffer written = bytes.clear().limit(getCount() * Pass.INDEXED_INDIRECT_BYTES);
        allocate(capacity * GROWTH);
        bytes.put(written).clear();
        commands.position(getCount() * Pass.INDEXED_INDIRECT_INTS);
    }

    private void allocate(int commandCapacity) {
        capacity = commandCapacity;
        bytes = ByteBuffer.allocateDirect(commandCapacity * Pass.INDEXED_INDIRECT_BYTES).order(ByteOrder.nativeOrder());
        commands = bytes.asIntBuffer();
    }
}
