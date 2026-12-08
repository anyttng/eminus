package com.eminus.compat.iris.dh;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

final class DhMaterials {
    static final int UNKNOWN = 0;
    static final int LEAVES = 1;
    static final int STONE = 2;
    static final int WOOD = 3;
    static final int METAL = 4;
    static final int DIRT = 5;
    static final int LAVA = 6;
    static final int DEEPSLATE = 7;
    static final int SNOW = 8;
    static final int SAND = 9;
    static final int TERRACOTTA = 10;
    static final int NETHER_STONE = 11;
    static final int WATER = 12;
    static final int GRASS = 13;
    static final int AIR = 14;
    static final int ILLUMINATED = 15;

    static final ToIntFunction<BlockState> CLASSES = DhMaterials::classOf;

    private static final int DARK = 0;
    private static final Set<ResourceKey<BlockSoundSet>> WOOD_SOUNDS = Set.of(BlockSoundSets.WOOD,
            BlockSoundSets.NETHER_WOOD, BlockSoundSets.CHERRY_WOOD, BlockSoundSets.BAMBOO_WOOD, BlockSoundSets.STEM);
    private static final Map<MapColor, Integer> BY_MAP_COLOR = byMapColor();
    private static final Map<ResourceKey<BlockSoundSet>, Integer> BY_SOUND = bySound();

    private DhMaterials() {
    }

    static int classOf(BlockState state) {
        if (state.isAir()) {
            return AIR;
        }

        boolean isLit = state.getLightEmission() > DARK;
        if (state.getBlock() instanceof LiquidBlock) {
            return isLit ? LAVA : WATER;
        }
        if (isLit) {
            return ILLUMINATED;
        }
        if (state.getBlock() instanceof LeavesBlock) {
            return LEAVES;
        }

        @Nullable ResourceKey<BlockSoundSet> sound = state.getSounds().orElse(null);
        if (sound != null && WOOD_SOUNDS.contains(sound)) {
            return WOOD;
        }

        Integer byColor = BY_MAP_COLOR.get(state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        return byColor != null ? byColor : BY_SOUND.getOrDefault(sound, UNKNOWN);
    }

    private static Map<MapColor, Integer> byMapColor() {
        IdentityHashMap<MapColor, Integer> classes = new IdentityHashMap<>();
        put(classes, GRASS, MapColor.GRASS, MapColor.PLANT);
        put(classes, DIRT, MapColor.DIRT);
        put(classes, SAND, MapColor.SAND);
        put(classes, SNOW, MapColor.SNOW);
        put(classes, STONE, MapColor.STONE);
        put(classes, DEEPSLATE, MapColor.DEEPSLATE);
        put(classes, NETHER_STONE, MapColor.NETHER, MapColor.CRIMSON_NYLIUM, MapColor.WARPED_NYLIUM);
        put(classes, WOOD, MapColor.WOOD);
        put(classes, METAL, MapColor.METAL);
        put(classes, TERRACOTTA, MapColor.TERRACOTTA_WHITE, MapColor.TERRACOTTA_ORANGE, MapColor.TERRACOTTA_MAGENTA,
                MapColor.TERRACOTTA_LIGHT_BLUE, MapColor.TERRACOTTA_YELLOW, MapColor.TERRACOTTA_LIGHT_GREEN,
                MapColor.TERRACOTTA_PINK, MapColor.TERRACOTTA_GRAY, MapColor.TERRACOTTA_LIGHT_GRAY,
                MapColor.TERRACOTTA_CYAN, MapColor.TERRACOTTA_PURPLE, MapColor.TERRACOTTA_BLUE,
                MapColor.TERRACOTTA_BROWN, MapColor.TERRACOTTA_GREEN, MapColor.TERRACOTTA_RED,
                MapColor.TERRACOTTA_BLACK);
        return classes;
    }

    private static Map<ResourceKey<BlockSoundSet>, Integer> bySound() {
        IdentityHashMap<ResourceKey<BlockSoundSet>, Integer> classes = new IdentityHashMap<>();
        put(classes, METAL, BlockSoundSets.METAL, BlockSoundSets.IRON, BlockSoundSets.COPPER,
                BlockSoundSets.NETHERITE_BLOCK, BlockSoundSets.ANVIL, BlockSoundSets.CHAIN);
        put(classes, SAND, BlockSoundSets.SAND, BlockSoundSets.SUSPICIOUS_SAND);
        put(classes, SNOW, BlockSoundSets.SNOW, BlockSoundSets.POWDER_SNOW);
        put(classes, DIRT, BlockSoundSets.GRAVEL, BlockSoundSets.ROOTED_DIRT, BlockSoundSets.MUD);
        put(classes, DEEPSLATE, BlockSoundSets.DEEPSLATE, BlockSoundSets.DEEPSLATE_BRICKS,
                BlockSoundSets.DEEPSLATE_TILES, BlockSoundSets.POLISHED_DEEPSLATE);
        put(classes, NETHER_STONE, BlockSoundSets.NETHERRACK, BlockSoundSets.NYLIUM, BlockSoundSets.NETHER_BRICKS,
                BlockSoundSets.BASALT, BlockSoundSets.NETHER_ORE, BlockSoundSets.NETHER_GOLD_ORE,
                BlockSoundSets.SOUL_SOIL, BlockSoundSets.SOUL_SAND);
        put(classes, STONE, BlockSoundSets.STONE, BlockSoundSets.TUFF, BlockSoundSets.CALCITE,
                BlockSoundSets.DRIPSTONE_BLOCK);
        return classes;
    }

    @SafeVarargs
    private static <K> void put(Map<K, Integer> classes, int materialClass, K... keys) {
        for (K key : keys) {
            classes.put(key, materialClass);
        }
    }
}
