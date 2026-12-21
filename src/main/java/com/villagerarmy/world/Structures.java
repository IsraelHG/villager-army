package com.villagerarmy.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Questions about the world's generated structures (villages, temples, mineshafts...). */
public final class Structures {
    private Structures() {}

    /**
     * Whether a block is part of a structure: inside one of its pieces, not just somewhere near it.
     * (The chunk-wide check would count anything near a village or a mineshaft.)
     */
    public static boolean insideStructure(ServerLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()), ChunkStatus.STRUCTURE_REFERENCES);
        for (Structure structure : chunk.getAllReferences().keySet()) {
            if (level.structureManager().getStructureWithPieceAt(pos, structure).isValid()) return true;
        }
        return false;
    }
}
