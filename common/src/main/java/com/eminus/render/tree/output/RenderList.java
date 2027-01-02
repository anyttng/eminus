package com.eminus.render.tree.output;

import java.util.List;

import com.eminus.mesh.output.MeshSummary;
import com.eminus.render.tree.view.CameraFrame;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntMaps;

import org.jspecify.annotations.Nullable;

public record RenderList(List<MeshSummary> meshes, Long2IntMap borders, @Nullable CameraFrame walkedWith) {
    public static final int NO_BORDER_FACES = 0;
    public static final RenderList EMPTY = new RenderList(List.of());

    public RenderList(List<MeshSummary> meshes) {
        this(meshes, Long2IntMaps.EMPTY_MAP, null);
    }

    public int borderFaces(long key) {
        return borders.getOrDefault(key, NO_BORDER_FACES);
    }
}
