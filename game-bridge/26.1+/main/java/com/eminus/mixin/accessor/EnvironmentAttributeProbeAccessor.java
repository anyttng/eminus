package com.eminus.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.SpatialAttributeInterpolator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

@Mixin(EnvironmentAttributeProbe.class)
public interface EnvironmentAttributeProbeAccessor {
    @Accessor("level")
    @Nullable Level eminus$level();

    @Accessor("position")
    @Nullable Vec3 eminus$position();

    @Accessor("biomeInterpolator")
    SpatialAttributeInterpolator eminus$biomeInterpolator();
}
