package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.war.WarMarches;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

import java.util.function.Predicate;

/**
 * Caravans and troops follow the cells their road had when they left: a stretch they still have ahead stays until they are past.
 */
final class Voyageurs
{
    private Voyageurs()
    {
    }

    /** Whether one of them still has some of these cells ahead. */
    static boolean attendus(final MinecraftServer server, final long[] trace)
    {
        if (trace.length == 0)
        {
            return false;
        }
        final LongOpenHashSet cells = new LongOpenHashSet(trace.length);
        for (final long cell : trace)
        {
            cells.add(BlockPos.asLong(BlockPos.getX(cell), 0, BlockPos.getZ(cell)));
        }
        final Predicate<BlockPos> dessus = cell -> cells.contains(BlockPos.asLong(cell.getX(), 0, cell.getZ()));
        return Contracts.get(server).parcourt(dessus) || WarMarches.parcourt(dessus);
    }
}
