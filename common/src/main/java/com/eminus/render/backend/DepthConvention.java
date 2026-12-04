package com.eminus.render.backend;

import com.eminus.gpu.pipeline.DepthCompare;
import com.eminus.gpu.pipeline.PipelineSpec;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public record DepthConvention(boolean isZeroToOne, boolean isReversed) {
    private static final double LOW = 0.0;
    private static final double HIGH = 1.0;
    private static final float CLIP_SPAN = 2.0F;

    public static DepthConvention of(boolean isZeroToOne, boolean isReversed) {
        return new DepthConvention(isZeroToOne, isReversed);
    }

    public DepthCompare compare() {
        return isReversed ? DepthCompare.GREATER_OR_EQUAL : DepthCompare.LESS_OR_EQUAL;
    }

    public DepthCompare fartherWins() {
        return isReversed ? DepthCompare.LESS_OR_EQUAL : DepthCompare.GREATER_OR_EQUAL;
    }

    public double farthest() {
        return isReversed ? LOW : HIGH;
    }

    public double nearest() {
        return isReversed ? HIGH : LOW;
    }

    public PipelineSpec.Builder define(PipelineSpec.Builder builder) {
        builder.withDefine("FARTHEST", (float) farthest()).withDefine("NEAREST", (float) nearest());
        if (isZeroToOne) {
            builder.withDefine("DEPTH_ZERO_TO_ONE");
        }
        return isReversed ? builder.withDefine("DEPTH_REVERSED") : builder;
    }

    public Matrix4f forward(Matrix4fc projection, Matrix4f target) {
        target.set(projection);
        if (isReversed && isZeroToOne) {
            return target.m02(target.m03() - CLIP_SPAN * target.m02()).m12(target.m13() - CLIP_SPAN * target.m12())
                    .m22(target.m23() - CLIP_SPAN * target.m22()).m32(target.m33() - CLIP_SPAN * target.m32());
        }
        if (isReversed) {
            return target.m02(-target.m02()).m12(-target.m12()).m22(-target.m22()).m32(-target.m32());
        }
        if (isZeroToOne) {
            return target.m02(CLIP_SPAN * target.m02() - target.m03()).m12(CLIP_SPAN * target.m12() - target.m13())
                    .m22(CLIP_SPAN * target.m22() - target.m23()).m32(CLIP_SPAN * target.m32() - target.m33());
        }
        return target;
    }

    public String range() {
        return isZeroToOne ? "0..1" : "-1..1";
    }

    public String direction() {
        return isReversed ? "reversed" : "forward";
    }
}
