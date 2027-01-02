package com.eminus.frame.client;

import com.eminus.mixin.accessor.EnvironmentAttributeProbeAccessor;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.SpatialAttributeInterpolator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

public final class GameOwnFog {
    private static final float SAME_WITHIN_BLOCKS = 1.0F;

    private static @Nullable Level level;
    private static @Nullable EnvironmentAttributeSystem system;

    public static boolean isReplacedByMod(EnvironmentAttributeProbe probe) {
        return isReplaced(EnvironmentAttributes.FOG_START_DISTANCE, probe)
                || isReplaced(EnvironmentAttributes.FOG_END_DISTANCE, probe);
    }

    public static void forget() {
        level = null;
        system = null;
    }

    @SuppressWarnings("ReferenceEquality")
    private static boolean isReplaced(EnvironmentAttribute<Float> attribute, EnvironmentAttributeProbe probe) {
        EnvironmentAttributeProbeAccessor held = (EnvironmentAttributeProbeAccessor) probe;
        Level probed = held.eminus$level();
        Vec3 position = held.eminus$position();
        if (probed == null || position == null) {
            return false;
        }

        if (system == null || level != probed) {
            level = probed;
            system = EnvironmentAttributeSystem.builder().addDefaultLayers(probed).build();
        }

        system.invalidateTickCache();
        SpatialAttributeInterpolator biomes = held.eminus$biomeInterpolator();
        float set = probed.environmentAttributes().getValue(attribute, position, biomes);
        return Math.abs(set - system.getValue(attribute, position, biomes)) > SAME_WITHIN_BLOCKS;
    }

    private GameOwnFog() {
    }
}
