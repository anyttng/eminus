package com.eminus.ingest;

import com.eminus.Eminus;
import com.eminus.cell.DetailLevel;
import com.eminus.cell.VoxelEntry;
import com.eminus.cell.state.Dictionary;
import com.eminus.cell.state.StateTable;
import com.eminus.ingest.pyramid.SectionPyramid;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.PalettedContainer;

import org.jspecify.annotations.Nullable;

public final class SectionConverter {
    public static final String DICTIONARY_NAME = "biome";
    public static final int DEFAULT_SKY_LIGHT = VoxelEntry.MAX_LIGHT;
    public static final int DEFAULT_BLOCK_LIGHT = 0;

    private static final String UNREGISTERED_BIOME = Eminus.MODID + ":unregistered";
    private static final int FALLBACK_BIOME_ID = 0;
    private static final int NIBBLE_BITS = 4;
    private static final int ROW_BYTES = DataLayer.SIZE / SectionPyramid.SECTION_SIDE_BLOCKS;

    public static void convert(PalettedContainer<BlockState> blocks, BiomeWindow window, DataLayer skyLight,
            @Nullable DataLayer blockLight, StateTable states, Dictionary<String> biomes, SectionPyramid into) {
        into.reset();

        long[] level = into.getLevel(DetailLevel.MIN);
        Reference2IntMap<BlockState> known = into.getStateIds();

        for (int y = 0; y < SectionPyramid.SECTION_SIDE_BLOCKS; y++) {
            for (int z = 0; z < SectionPyramid.SECTION_SIDE_BLOCKS; z++) {
                for (int x = 0; x < SectionPyramid.SECTION_SIDE_BLOCKS; x++) {
                    BlockState state = blocks.get(x, y, z);
                    int stateId = known.getInt(state);
                    if (stateId == SectionPyramid.ABSENT) {
                        stateId = states.idOf(state);
                        known.put(state, stateId);
                    }

                    int biomeId = biomeId(window.at(x, y, z), biomes, into);
                    int light = VoxelEntry.light(
                            skyLight == null ? DEFAULT_SKY_LIGHT : skyLight.get(x, y, z),
                            blockLight == null ? DEFAULT_BLOCK_LIGHT : blockLight.get(x, y, z));

                    level[SectionPyramid.indexAt(SectionPyramid.SECTION_SIDE_BLOCKS, x, y, z)] =
                            VoxelEntry.pack(stateId, biomeId, light);
                }
            }
        }
    }

    public static boolean isLightDifferentFromBlank(@Nullable DataLayer skyLight, @Nullable DataLayer blockLight) {
        return !isFilledWith(skyLight, DEFAULT_SKY_LIGHT) || !isFilledWith(blockLight, DEFAULT_BLOCK_LIGHT);
    }

    public static DataLayer repeatBottomRow(DataLayer layer) {
        if (layer.isDefinitelyHomogenous()) {
            return layer.copy();
        }

        byte[] source = layer.getData();
        byte[] repeated = new byte[DataLayer.SIZE];
        for (int y = 0; y < SectionPyramid.SECTION_SIDE_BLOCKS; y++) {
            System.arraycopy(source, 0, repeated, y * ROW_BYTES, ROW_BYTES);
        }

        return new DataLayer(repeated);
    }

    private static boolean isFilledWith(@Nullable DataLayer layer, int value) {
        if (layer == null || layer.isDefinitelyFilledWith(value)) {
            return true;
        }

        if (layer.isDefinitelyHomogenous()) {
            return false;
        }

        byte packed = (byte) (value << NIBBLE_BITS | value);
        for (byte nibbles : layer.getData()) {
            if (nibbles != packed) {
                return false;
            }
        }

        return true;
    }

    private static int biomeId(@Nullable Holder<Biome> holder, Dictionary<String> biomes, SectionPyramid into) {
        if (holder == null) {
            return VoxelEntry.KEPT_BIOME;
        }

        Reference2IntMap<Holder<Biome>> known = into.getBiomeIds();
        int id = known.getInt(holder);
        if (id == SectionPyramid.ABSENT) {
            id = idOf(holder, biomes);
            known.put(holder, id);
        }

        return id;
    }

    private static int idOf(Holder<Biome> holder, Dictionary<String> biomes) {
        String key = holder.unwrapKey().map(ResourceKeyIds::toText).orElse(UNREGISTERED_BIOME);
        int known = biomes.id(key);
        if (known != Dictionary.MISSING) {
            return known;
        }

        int id = biomes.register(key);
        if (id > VoxelEntry.MAX_BIOME_ID) {
            Eminus.LOGGER.error("The biome dictionary passed {} entries at {}; the voxel entry cannot hold that id.",
                    VoxelEntry.MAX_BIOME_ID, key);
            return FALLBACK_BIOME_ID;
        }

        return id;
    }

    private SectionConverter() {
    }
}
