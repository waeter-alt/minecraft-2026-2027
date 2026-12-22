package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateStores;
import net.minecraft.server.MinecraftServer;

/**
 * The gifts of /admin to a town. Only what is asked is created, and nothing past the room the town has: a treasury is
 * never filled over its capacity, a crate with no rack to go to is never made.
 */
public final class AdminGifts
{
    private AdminGifts()
    {
    }

    /** What a gift did. */
    public record Gift(boolean ok, long given, String message)
    {
    }

    public static Gift influence(final MinecraftServer server, final IColony colony, final long amount, final String who)
    {
        final long before = Influence.get(server, colony.getID());
        final long after = Influence.add(server, colony.getID(), amount, "don admin (" + who + ")");
        final long given = after - before;
        return new Gift(given > 0, given, "+" + given + " ★ pour " + colony.getName() + ".");
    }

    /** Credits {@code min(amount, room)}: the rest is refused, never lost nor stored past the capacity. */
    public static Gift couronnes(final MinecraftServer server, final IColony colony, final long amount)
    {
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        final long given = Math.max(0, Math.min(amount, treasury.room(colony)));
        if (given > 0)
        {
            treasury.credit(colony, given);
        }
        final long refused = amount - given;
        if (given == 0)
        {
            return new Gift(false, 0, "Coffre de " + colony.getName() + " plein : rien versé.");
        }
        return new Gift(true, given, given + " versées à " + colony.getName() + (refused > 0 ? ", " + refused + " refusées : coffre plein." : "."));
    }

    /** Files crates in the town's warehouse; those with no room are simply not made. */
    public static Gift caisses(final IColony colony, final Crate crate, final int count)
    {
        if (!CrateStores.hasWarehouse(colony))
        {
            return new Gift(false, 0, colony.getName() + " n'a pas d'entrepôt : aucune caisse rangée.");
        }
        final int stored = Contracts.store(colony, crate, count);
        return new Gift(stored > 0, stored, stored + " / " + count + " " + crate.displayName() + " rangées dans l'entrepôt de " + colony.getName()
                                             + (stored < count ? " (plus de place)." : "."));
    }
}
