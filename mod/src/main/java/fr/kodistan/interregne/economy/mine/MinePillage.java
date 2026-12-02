package fr.kodistan.interregne.economy.mine;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.economy.RegionalTreasury;
import net.minecraft.server.level.ServerLevel;

/**
 * A mine brought down by an assault (a declared war: MineColonies' raids are off) is pillaged: the gold its owner left in it
 * goes to the attacker's treasury and its heaps vanish. Collected gold is safe in the treasury, which an assault loots apart
 * (WarAssaults' flat loot per building).
 */
public final class MinePillage
{
    private MinePillage()
    {
    }

    /**
     * Couronnes the assault takes from this stock, out of whole Couronnes ({@link MineTuning#PILLAGE_PERCENT}).
     */
    public static long share(final long stockMilli)
    {
        return stockMilli / MineTuning.MILLI * MineTuning.PILLAGE_PERCENT / 100;
    }

    /**
     * Moves the mine's gold to the attacker's treasury, like the building loot uncapped by the treasury's room; the mine keeps
     * what the share leaves (a fraction of a Couronne when it is all). Returns the Couronnes taken.
     */
    public static long pillage(final RegionalTreasury treasury, final IColony attacker, final BuildingMineCouronnes mine)
    {
        final long taken = share(mine.stockMilli());
        if (taken <= 0)
        {
            return 0;
        }
        mine.setStockMilli(mine.stockMilli() - taken * MineTuning.MILLI);
        treasury.credit(attacker, taken);
        return taken;
    }

    /**
     * The same in the world: the heaps go with the gold, and are laid again from the stock once the mine is rebuilt.
     */
    public static long pillage(final ServerLevel level, final IColony attacker, final BuildingMineCouronnes mine)
    {
        final long taken = pillage(RegionalTreasury.get(level.getServer()), attacker, mine);
        MinePiles.clear(level, mine);
        mine.shownHeaps = -1;
        return taken;
    }
}
