package fr.kodistan.interregne.deplacement;

import net.minecraft.world.level.ChunkPos;
import java.util.function.Function;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Écrit d'un coup, dans le vrai monde, des cases dont l'état final est déjà connu (conception sans arrêt, § 5) : aucun bloc n'est
 * prévenu qu'il part ou qu'il arrive, rien ne tombe ni ne se vide. Lumière et joueurs viennent après ({@link Enregistrement}).
 */
final class Bascule
{
    private Bascule()
    {
    }

    /** @param neuves les entités de bloc, déjà remplies, des cases qui en ont une */
    static List<Enregistrement.Case> ecrire(final ServerLevel level, final Map<BlockPos, BlockState> cases, final Map<BlockPos, BlockEntity> neuves)
    {
        return ecrire(level, cases, neuves, level::getChunkAt);
    }

    /** Les mêmes écritures dans des chunks jetables, que le monde ne connaît pas. */
    static void essayer(final ServerLevel level, final Map<BlockPos, BlockState> cases)
    {
        final Map<ChunkPos, LevelChunk> jetables = new HashMap<>();
        ecrire(level, cases, Map.of(), p -> jetables.computeIfAbsent(new ChunkPos(p), c -> new LevelChunk(level, c)));
    }

    private static List<Enregistrement.Case> ecrire(final ServerLevel level, final Map<BlockPos, BlockState> cases, final Map<BlockPos, BlockEntity> neuves,
      final Function<BlockPos, LevelChunk> chunks)
    {
        final boolean vrai = !cases.isEmpty() && chunks.apply(cases.keySet().iterator().next()) == level.getChunkAt(cases.keySet().iterator().next());
        // Toutes d'abord : tourné sur place, un coffre arrive là où un autre était
        for (final BlockPos p : cases.keySet())
        {
            if (vrai && level.getBlockState(p).hasBlockEntity())
            {
                level.getChunkAt(p).removeBlockEntity(p);
            }
        }
        final List<Enregistrement.Case> changees = new ArrayList<>();
        cases.forEach((p, etat) -> {
            final LevelChunk chunk = chunks.apply(p);
            final LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(p.getY()));
            final int x = SectionPos.sectionRelative(p.getX());
            final int z = SectionPos.sectionRelative(p.getZ());
            final boolean vide = section.hasOnlyAir();
            final BlockState avant = section.setBlockState(x, SectionPos.sectionRelative(p.getY()), z, etat);
            if (avant != etat)
            {
                for (final Heightmap.Types type : ChunkStatus.FULL.heightmapsAfter())
                {
                    chunk.getOrCreateHeightmapUnprimed(type).update(x, p.getY(), z, etat);
                }
                if (vrai && vide != section.hasOnlyAir())
                {
                    level.getChunkSource().getLightEngine().updateSectionStatus(p, section.hasOnlyAir());
                }
                chunk.setUnsaved(true);
                if (vrai && etat.getBlock() instanceof LiquidBlock)
                {
                    level.scheduleTick(p, etat.getFluidState().getType(), etat.getFluidState().getType().getTickDelay(level));
                }
            }
            if (avant != etat || etat.hasBlockEntity())
            {
                changees.add(new Enregistrement.Case(p, avant, etat));
            }
        });
        neuves.forEach((p, be) -> {
            level.getChunkAt(p).addAndRegisterBlockEntity(be);
            level.getChunkAt(p).setUnsaved(true);
        });
        return changees;
    }
}
