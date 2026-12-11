package fr.kodistan.interregne.rpg.xp;

import com.minecolonies.api.colony.IColony;
import net.minecraft.core.BlockPos;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Building jobs that cost nobody anything (creative player, or no player at all): InstantBuilder still posts the
 * MineColonies construction event for them, so without this mark every hut a steward or a test raises for free would
 * give the whole colony its XP.
 * <p>
 * Kept in memory only: a server restart in the middle of a free job forgets the mark, and that job then gives the XP
 * (accepted, docs/rpg-xp.md).
 */
public final class ChantiersGratuits
{
    private record Cle(int colonie, long position)
    {
    }

    private static final Set<Cle> MARQUES = ConcurrentHashMap.newKeySet();

    private ChantiersGratuits()
    {
    }

    /** The job of {@code colonie} at {@code position} (the work order's position) was launched for free. */
    public static void marquer(final int colonie, final BlockPos position)
    {
        MARQUES.add(new Cle(colonie, position.asLong()));
    }

    public static void marquer(final IColony colonie, final BlockPos position)
    {
        marquer(colonie.getID(), position);
    }

    /** Whether that job was free, and forgets it: each mark answers once. */
    public static boolean consommer(final int colonie, final BlockPos position)
    {
        return MARQUES.remove(new Cle(colonie, position.asLong()));
    }

    public static boolean consommer(final IColony colonie, final BlockPos position)
    {
        return consommer(colonie.getID(), position);
    }

    /** Forgets every mark, e.g. when a server stops and another world opens in the same game. */
    public static void vider()
    {
        MARQUES.clear();
    }
}
