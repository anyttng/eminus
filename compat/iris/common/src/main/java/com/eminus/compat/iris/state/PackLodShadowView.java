package com.eminus.compat.iris.state;

import com.eminus.render.far.shadow.SnappedLightView;
import com.eminus.render.far.shadow.WideShadowMaps;

import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.properties.PackShadowDirectives;
import net.irisshaders.iris.shadows.ShadowMatrices;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.CameraUniforms;

import net.minecraft.util.Mth;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

public final class PackLodShadowView {
    private static final int NO_MAP = 0;
    private static final float HALVES_PER_WIDTH = 2.0F;
    private static final float DISTANT_HORIZONS_PLANE = -1.0F;
    private static final int NEAR_SIDE = -1;
    private static final int FAR_SIDE = 1;
    private static final int BLOCKS_PER_CHUNK = 16;

    private static final boolean IS_PACK_RANGE_ZERO_TO_ONE = false;
    private static final Matrix4fc NO_MATRIX = new Matrix4f();

    private static final SnappedLightView LIGHT = new SnappedLightView();
    private static final SnappedLightView WIDE_LIGHT = new SnappedLightView();
    private static final Matrix4f WIDE_PROJECTION = new Matrix4f();

    private PackLodShadowView() {
    }

    public static Matrix4fc snappedView(PackDirectives directives) {
        trySnap(directives);
        return LIGHT.getView();
    }

    public static Matrix4fc packRangeProjection(PackDirectives directives) {
        return ShadowProjection.toPackRange(packProjection(directives.getShadowDirectives()));
    }

    public static int distanceBlocks(PackDirectives directives) {
        if (!IrisFarState.hasLodShadowMap() || !trySnap(directives)) {
            return NO_MAP;
        }
        return Math.round(LIGHT.getTexelBlocks() * directives.getShadowDirectives().getResolution() / HALVES_PER_WIDTH);
    }

    public static int reachBlocks(PackDirectives directives) {
        int distanceBlocks = distanceBlocks(directives);
        return distanceBlocks == NO_MAP ? NO_MAP
                : Math.max(distanceBlocks, IrisFarState.getWideLodShadowReachBlocks());
    }

    public static int wideCount(PackDirectives directives) {
        return distanceBlocks(directives) == NO_MAP ? NO_MAP : wideMaps(directives).getCount();
    }

    public static Matrix4fc wideView(PackDirectives directives, int map) {
        if (map >= wideCount(directives)) {
            return NO_MATRIX;
        }
        Vector3d camera = CameraUniforms.getUnshiftedCameraPosition();
        WIDE_LIGHT.snapWide(LIGHT.getView(), wideMaps(directives).getTexelBlocks(map), camera.x, camera.y, camera.z);
        return WIDE_LIGHT.getView();
    }

    public static Matrix4fc wideProjection(PackDirectives directives, int map) {
        return map >= wideCount(directives) ? NO_MATRIX
                : wideMaps(directives).projection(map, IS_PACK_RANGE_ZERO_TO_ONE, WIDE_PROJECTION);
    }

    private static WideShadowMaps wideMaps(PackDirectives directives) {
        PackShadowDirectives shadow = directives.getShadowDirectives();
        return WideShadowMaps.of(1.0F / packProjection(shadow).m00(),
                IrisFarState.getWideLodShadowReachBlocks(), shadow.getResolution(),
                IrisFarState.getMaxWideLodShadowSideTexels());
    }

    private static boolean trySnap(PackDirectives directives) {
        PackShadowDirectives shadow = directives.getShadowDirectives();
        Matrix4f packView = ShadowRenderer.createShadowModelView(directives.getSunPathRotation(),
                shadow.getIntervalSize(), shadow.getNearPlane(), shadow.getFarPlane()).last().pose();
        Vector3d camera = CameraUniforms.getUnshiftedCameraPosition();
        return LIGHT.trySnap(packView, packProjection(shadow), shadow.getResolution(), camera.x, camera.y, camera.z);
    }

    // Must equal the projection ShadowRenderer builds for its shadow pass, which draws the map this looks up.
    private static Matrix4f packProjection(PackShadowDirectives shadow) {
        Float fov = shadow.getFov();
        if (fov != null) {
            return ShadowMatrices.createPerspectiveMatrix(fov);
        }
        return ShadowMatrices.createOrthoMatrix(shadow.getDistance(), planeBlocks(shadow.getNearPlane(), NEAR_SIDE),
                planeBlocks(shadow.getFarPlane(), FAR_SIDE));
    }

    private static float planeBlocks(float plane, int side) {
        return Mth.equal(plane, DISTANT_HORIZONS_PLANE) ? side * DHCompat.getRenderDistance() * BLOCKS_PER_CHUNK : plane;
    }
}
