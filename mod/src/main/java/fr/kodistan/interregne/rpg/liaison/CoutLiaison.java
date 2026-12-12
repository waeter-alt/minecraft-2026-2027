package fr.kodistan.interregne.rpg.liaison;

import fr.kodistan.interregne.Config;

/**
 * Price in Couronnes of binding one spell at the Spell Binding Table, by spell rank (docs/rpg-liaison.md, « Prix »).
 * Read by the server (check and payment) and by the client screen, from the same synced SERVER config. No Spell Engine
 * type here: JUnit reads it without the mod.
 */
public final class CoutLiaison
{
    /** Same values as the config default: ranks 0-1, 2, 3, 4. */
    static final long[] DEFAUT = {80, 200, 500, 1200};

    private CoutLiaison()
    {
    }

    /**
     * Price for a spell of this rank, with the server config.
     */
    public static long prix(final int rang)
    {
        return prix(Config.RPG_SPELL_BINDING_COSTS.get(), rang);
    }

    /**
     * The first price for ranks 0 and 1 (and anything below), then one per rank; ranks past the list pay the last
     * price. An unreadable list (empty, a non-number, a negative price) falls back to {@link #DEFAUT} as a whole, so a
     * typo never makes binding free.
     */
    public static long prix(final String config, final int rang)
    {
        final long[] prix = lire(config);
        final int index = Math.min(Math.max(rang - 1, 0), prix.length - 1);
        return prix[index];
    }

    static long[] lire(final String config)
    {
        if (config == null || config.isBlank())
        {
            return DEFAUT;
        }
        final String[] parts = config.split(",");
        final long[] prix = new long[parts.length];
        for (int i = 0; i < parts.length; i++)
        {
            try
            {
                prix[i] = Long.parseLong(parts[i].trim());
            }
            catch (final NumberFormatException e)
            {
                return DEFAUT;
            }
            if (prix[i] < 0)
            {
                return DEFAUT;
            }
        }
        return prix;
    }
}
