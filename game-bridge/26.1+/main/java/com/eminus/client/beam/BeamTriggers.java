package com.eminus.client.beam;

import java.util.List;

import com.eminus.beam.BeamSection;
import com.eminus.beam.BeamSet;
import com.eminus.beam.BeamWatch;
import com.eminus.ingest.ChunkRefusals;

import it.unimi.dsi.fastutil.longs.LongList;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

public final class BeamTriggers {
    private static final int PYRAMID_REACH_BLOCKS = 4;

    public static void ticked(BeamSet beams, Level level, BlockPos pos, BeaconBlockEntity beacon) {
        BeaconScan scan = (BeaconScan) beacon;
        BeamWatch watch = scan.eminus$getBeamWatch();
        if (ChunkRefusals.isRefusing(level, SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ())) || !isServed(level, pos)) {
            watch.unsettle();
            return;
        }

        if (!watch.trySettle(level.getGameTime(), scan.eminus$getLastCheckY() == level.getMinY() - 1)) {
            return;
        }

        List<BeamSection> changed = watch.changed(beacon.getBeamSections());
        if (changed != null) {
            beams.put(pos.asLong(), changed);
        }
    }

    public static void blockChanged(BeamSet beams, Level level, BlockPos pos) {
        if (beams.isHolding(pos.asLong()) && !(level.getBlockEntity(pos) instanceof BeaconBeamOwner)) {
            beams.remove(pos.asLong());
        }
    }

    public static void chunkArrived(BeamSet beams, LevelChunk chunk) {
        LongList held = beams.inChunk(chunk.getPos().x(), chunk.getPos().z());
        for (int index = 0; index < held.size(); index++) {
            long pos = held.getLong(index);
            if (!(chunk.getBlockEntities().get(BlockPos.of(pos)) instanceof BeaconBeamOwner)) {
                beams.remove(pos);
            }
        }
    }

    private static boolean isServed(Level level, BlockPos pos) {
        for (int chunkX = SectionPos.blockToSectionCoord(pos.getX() - PYRAMID_REACH_BLOCKS);
                chunkX <= SectionPos.blockToSectionCoord(pos.getX() + PYRAMID_REACH_BLOCKS); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(pos.getZ() - PYRAMID_REACH_BLOCKS);
                    chunkZ <= SectionPos.blockToSectionCoord(pos.getZ() + PYRAMID_REACH_BLOCKS); chunkZ++) {
                if (!level.getChunkSource().hasChunk(chunkX, chunkZ)) {
                    return false;
                }
            }
        }

        return true;
    }

    private BeamTriggers() {
    }
}
