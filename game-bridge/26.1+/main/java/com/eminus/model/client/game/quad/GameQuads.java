package com.eminus.model.client.game.quad;

import java.util.List;

import com.eminus.model.client.game.sprite.GameSprite;
import com.eminus.model.port.ModelQuad;

import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;

import org.joml.Vector3fc;

public final class GameQuads {
    private static final Direction[] FACES = Direction.values();

    public static void gather(List<?> parts, List<ModelQuad> into) {
        boolean isSmooth = parts.isEmpty() || ((BlockStateModelPart) parts.getFirst()).useAmbientOcclusion();
        for (Object part : parts) {
            BlockStateModelPart modelPart = (BlockStateModelPart) part;
            add(modelPart.getQuads(null), isSmooth, into);
            for (Direction face : FACES) {
                add(modelPart.getQuads(face), isSmooth, into);
            }
        }
    }

    static ModelQuad of(BakedQuad quad, boolean isSmooth) {
        Vector3fc[] corners = new Vector3fc[ModelQuad.CORNER_COUNT];
        float[] uvs = new float[ModelQuad.CORNER_COUNT * 2];

        for (int corner = 0; corner < ModelQuad.CORNER_COUNT; corner++) {
            corners[corner] = quad.position(corner);
            long packed = quad.packedUV(corner);
            uvs[corner * 2] = UVPair.unpackU(packed);
            uvs[corner * 2 + 1] = UVPair.unpackV(packed);
        }

        BakedQuad.MaterialInfo material = quad.materialInfo();
        return new ModelQuad(corners, uvs, new GameSprite(material.sprite()), material.tintIndex(),
                material.layer().translucent(), material.lightEmission(), quad.direction(),
                QuadShade.face(material, quad.direction()), isSmooth);
    }

    private static void add(List<BakedQuad> quads, boolean isSmooth, List<ModelQuad> into) {
        for (BakedQuad quad : quads) {
            into.add(of(quad, isSmooth));
        }
    }

    private GameQuads() {
    }
}
