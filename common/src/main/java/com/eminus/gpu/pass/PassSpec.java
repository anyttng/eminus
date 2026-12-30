package com.eminus.gpu.pass;

import java.util.OptionalDouble;

import com.eminus.gpu.texture.Texture;

import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

public record PassSpec(
        String label,
        @Nullable Texture color,
        @Nullable Vector4fc clearColor,
        @Nullable Texture depth,
        OptionalDouble clearDepth,
        @Nullable Area area) {

    public record Area(int x, int y, int widthTexels, int heightTexels) {
    }

    public static PassSpec of(String label, Texture color, @Nullable Vector4fc clearColor) {
        return new PassSpec(label, color, clearColor, null, OptionalDouble.empty(), null);
    }

    public static PassSpec depthOnly(String label, Texture depth, OptionalDouble clearDepth) {
        return new PassSpec(label, null, null, depth, clearDepth, null);
    }

    public PassSpec withDepth(Texture depth, OptionalDouble clearDepth) {
        return new PassSpec(label, color, clearColor, depth, clearDepth, area);
    }

    public PassSpec within(Area drawn) {
        return new PassSpec(label, color, clearColor, depth, clearDepth, drawn);
    }

    public Area getArea() {
        Texture target = getTarget();
        return area != null ? area : new Area(0, 0, target.getWidthTexels(), target.getHeightTexels());
    }

    public Texture getTarget() {
        Texture target = color != null ? color : depth;
        if (target == null) {
            throw new IllegalStateException("Pass " + label + " has neither a color nor a depth target");
        }
        return target;
    }
}
