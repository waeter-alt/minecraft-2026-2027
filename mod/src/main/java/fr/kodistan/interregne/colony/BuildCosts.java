package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.Couronnes;
import net.minecraft.world.item.Item;

/**
 * Single source of truth for construction prices and durations. The server charges and builds with it, and the
 * client uses it for display: NeoForge syncs server configs to every client on login, so both read the same values.
 */
public final class BuildCosts
{
    /**
     * Highest MineColonies building level.
     */
    public static final int MAX_LEVEL = 5;

    private BuildCosts()
    {
    }

    /**
     * The coin shown next to prices.
     */
    public static Item paymentItem()
    {
        return Couronnes.COURONNE.get();
    }

    public static int forLevel(final int targetLevel)
    {
        return Config.COST_PER_LEVEL.get() * Math.max(1, targetLevel);
    }

    /**
     * The price of a building of this type reaching this level: the town hall's level 1 is free (otherwise a new player,
     * with no Couronne, could never found a colony), and the barracks builds its four towers in the same order, so it
     * costs {@link fr.kodistan.interregne.garrison.Caserne#MULTIPLICATEUR_PRIX} times more.
     */
    public static int forLevel(final String buildingId, final int targetLevel)
    {
        if ("townhall".equals(buildingId) && targetLevel <= 1)
        {
            return 0;
        }
        return forLevel(targetLevel) * (fr.kodistan.interregne.garrison.Caserne.ID.equals(buildingId) ? fr.kodistan.interregne.garrison.Caserne.MULTIPLICATEUR_PRIX : 1);
    }

    public static int forRepair()
    {
        return Config.REPAIR_COST.get();
    }

    public static int forDecoration()
    {
        return Config.DECORATION_COST.get();
    }

    /**
     * A decoration of this many blocks: one Couronne per so many blocks, at least the flat decoration cost.
     */
    public static int forDecoration(final long blocks)
    {
        return (int) Math.max(forDecoration(), blocks / Config.DECORATION_BLOCKS_PER_COURONNE.get());
    }

    /**
     * A path traced by hand: so many Couronnes per block of its length.
     */
    public static long forPath(final int length)
    {
        return (long) Config.PATH_COST_PER_BLOCK.get() * Math.max(0, length);
    }

    /**
     * A terraforming gesture: the path's price for each block of ground moved.
     */
    public static long forTerra(final int blocs)
    {
        return (long) Config.PATH_COST_PER_BLOCK.get() * Math.max(0, blocs);
    }

    /**
     * Construction time of a building reaching this level: from the minimum at level 1 to the maximum at level 5.
     */
    public static int secondsForLevel(final int targetLevel)
    {
        final int min = Config.MIN_BUILD_SECONDS.get();
        final int max = Math.max(min, Config.MAX_BUILD_SECONDS.get());
        final int level = Math.clamp(targetLevel, 1, MAX_LEVEL);
        return min + (max - min) * (level - 1) / (MAX_LEVEL - 1);
    }

    /**
     * Construction time of a repair or a decoration.
     */
    public static int secondsForFlat()
    {
        return Config.MIN_BUILD_SECONDS.get();
    }

    /**
     * "45 s", "1 min", "1 min 30".
     */
    public static String formatSeconds(final int seconds)
    {
        if (seconds < 60)
        {
            return seconds + " s";
        }
        if (seconds >= 3600)
        {
            // Long waits read in hours: « 20 h 12 min », not « 1212 min »
            final int minutes = seconds / 60 % 60;
            return seconds / 3600 + " h" + (minutes == 0 ? "" : " " + minutes + " min");
        }
        final int rest = seconds % 60;
        return seconds / 60 + " min" + (rest == 0 ? "" : " " + (rest < 10 ? "0" : "") + rest);
    }
}
