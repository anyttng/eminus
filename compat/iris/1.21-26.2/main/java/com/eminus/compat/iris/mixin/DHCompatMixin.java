package com.eminus.compat.iris.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.eminus.compat.iris.IrisShaderPack;
import com.eminus.compat.iris.state.IrisFarState;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import org.joml.Matrix4f;

@Mixin(targets = "net.irisshaders.iris.compat.dh.DHCompat")
public class DHCompatMixin {
    @ModifyReturnValue(method = "getRenderDistance()I", at = @At("RETURN"))
    private static int eminus$reachFarLayer(int chunks) {
        return IrisShaderPack.shadowReachChunks(chunks);
    }

    @ModifyReturnValue(method = "getProjection()Lorg/joml/Matrix4f;", at = @At("RETURN"))
    private static Matrix4f eminus$farProjection(Matrix4f projection) {
        return IrisFarState.isDistantHorizons() ? new Matrix4f(IrisFarState.getProjection()) : projection;
    }

    @ModifyReturnValue(method = "getNearPlane()F", at = @At("RETURN"))
    private static float eminus$farNearPlane(float plane) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getNearPlaneBlocks() : plane;
    }

    @ModifyReturnValue(method = "getFarPlane()F", at = @At("RETURN"))
    private static float eminus$farFarPlane(float plane) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getFarPlaneBlocks() : plane;
    }

    @ModifyReturnValue(method = "getDepthTex()I", at = @At("RETURN"))
    private int eminus$farDepth(int texture) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getDepthTextureId() : texture;
    }

    @ModifyReturnValue(method = "getDepthTexNoTranslucent()I", at = @At("RETURN"))
    private int eminus$farOpaqueDepth(int texture) {
        return IrisFarState.isDistantHorizons() ? IrisFarState.getOpaqueDepthTextureId() : texture;
    }
}
