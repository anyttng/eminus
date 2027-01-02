package com.eminus.render.far.client.shadow;

import java.util.List;
import java.util.Objects;

import com.eminus.cell.CellFrame;
import com.eminus.frame.client.GameFrame;
import com.eminus.gpu.Gpu;
import com.eminus.gpu.buffer.Buffer;
import com.eminus.gpu.buffer.TexelView;
import com.eminus.gpu.pass.Pass;
import com.eminus.handoff.client.NearSectionTable;
import com.eminus.mesh.output.MeshSummary;
import com.eminus.model.client.ModelAtlas;
import com.eminus.render.arena.MeshSlots;
import com.eminus.render.far.CameraOrigin;
import com.eminus.render.far.DrawCommands;
import com.eminus.render.far.client.pass.AlphaCuts;
import com.eminus.render.far.client.pass.FarFrame;
import com.eminus.render.far.client.pass.IndirectCommands;
import com.eminus.render.far.shadow.ShadowCasterVolume;
import com.eminus.render.far.shadow.ShadowSquare;

import it.unimi.dsi.fastutil.longs.Long2IntFunction;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class FarShadow implements AutoCloseable {
    private static final int FIRST_COMMAND = 0;

    private final Gpu gpu;
    private final FarFrame frame;
    private final DrawCommands commands = new DrawCommands(IndirectCommands.START_COMMANDS);
    private final FrustumIntersection frustum = new FrustumIntersection();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final ShadowCasterVolume casters = new ShadowCasterVolume();
    private final Vector3f lightTravel = new Vector3f();
    private final boolean hasPieces;

    private IndirectCommands indirect;
    private @Nullable TexelView nearTexels;

    private FarShadow(Gpu gpu, FarFrame frame, IndirectCommands indirect, ShadowQuads quads) {
        this.gpu = gpu;
        this.frame = frame;
        this.indirect = indirect;
        this.hasPieces = quads.isPieces();
    }

    public static FarShadow create(Gpu gpu, ShadowQuads quads) {
        return new FarShadow(gpu, FarFrame.create(gpu), IndirectCommands.create(gpu, IndirectCommands.START_COMMANDS),
                quads);
    }

    public boolean tryWrite(List<MeshSummary> meshes, List<MeshSummary> translucent, Long2IntFunction borderFaces,
            MeshSlots slots, CellFrame cells, GameFrame game, ModelAtlas atlas, NearSectionTable near,
            Matrix4fc cameraViewProjection, Matrix4fc shadowView, Matrix4fc shadowProjection) {
        return tryWrite(meshes, translucent, borderFaces, slots, cells, game, atlas, near, cameraViewProjection,
                ShadowSquare.whole(shadowView, shadowProjection));
    }

    boolean tryWrite(List<MeshSummary> meshes, List<MeshSummary> translucent, Long2IntFunction borderFaces,
            MeshSlots slots, CellFrame cells, GameFrame game, ModelAtlas atlas, NearSectionTable near,
            Matrix4fc cameraViewProjection, ShadowSquare square) {
        project(cameraViewProjection, square);
        commands.writeShadow(meshes, translucent, borderFaces, slots, cells, frustum, casters, hasPieces,
                game.eyeX(), game.eyeY(), game.eyeZ());
        if (commands.getCount() == 0) {
            return false;
        }

        writeIndirect();
        nearTexels = near.getTexels();
        frame.write(viewProjection, view, cells.getMinBlockY(), atlas, near.getSections(), game.shade(), game.hasSmoothLighting(),
                game.hasRgss(), game.anisotropy(), CameraOrigin.of(game.eyeX(), game.eyeY(), game.eyeZ()),
                FarFrame.NO_TARGET, FarFrame.NO_TARGET, AlphaCuts.OWN);
        return true;
    }

    private void project(Matrix4fc cameraViewProjection, ShadowSquare square) {
        view.set(square.view());
        projection.set(square.projection());
        projection.mul(view, viewProjection);
        frustum.set(viewProjection);
        casters.set(cameraViewProjection, view.positiveZ(lightTravel).negate(), square);
        square.placedProjection().mul(view, viewProjection);
    }

    private void writeIndirect() {
        if (indirect.getCapacity() < commands.getCapacity()) {
            indirect.close();
            indirect = IndirectCommands.create(gpu, commands.getCapacity());
        }

        indirect.write(commands);
    }

    public Matrix4fc getView() {
        return view;
    }

    public Matrix4fc getProjection() {
        return projection;
    }

    public Buffer getFrameBuffer() {
        return frame.getBuffer();
    }

    public TexelView getNearTexels() {
        return Objects.requireNonNull(nearTexels, "a shadow is bound only after it was written");
    }

    public int getOpaqueCount() {
        return commands.getOpaqueCount();
    }

    public int getTranslucentCount() {
        return commands.getTranslucentCount();
    }

    public void draw(Pass pass) {
        pass.quadIndices(commands.getLargestIndexCount());
        pass.drawIndexedIndirect(indirect.getBuffer(), FIRST_COMMAND, commands.getOpaqueCount());
    }

    public void drawTranslucent(Pass pass) {
        pass.quadIndices(commands.getLargestIndexCount());
        pass.drawIndexedIndirect(indirect.getBuffer(), commands.getOpaqueCount(), commands.getTranslucentCount());
    }

    @Override
    public void close() {
        indirect.close();
        frame.close();
    }
}
