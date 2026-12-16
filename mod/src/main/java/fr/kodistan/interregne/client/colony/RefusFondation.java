package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.colony.FondationLimites;

/**
 * MineColonies' refusals of a founding spot, said in one plain sentence (its own texts tell a story of Herobrine's family and
 * trade routes). Pure: {@code RefusFondationTest}.
 */
public final class RefusFondation
{
    public static final String TROP_PRES_SPAWN = "com.minecolonies.core.founding.tooclosetospawn";
    public static final String TROP_LOIN_SPAWN = "com.minecolonies.core.founding.toofarfromspawn";
    public static final String TROP_PRES_VILLE = "com.minecolonies.core.founding.tooclosetocolony";
    /** Chunk side: MineColonies counts the distance between towns in chunks. */
    private static final int CHUNK = 16;

    private RefusFondation()
    {
    }

    /**
     * @param cle  the translation key MineColonies sent
     * @param args its arguments (a distance in blocks, or in chunks between towns)
     */
    public static String phrase(final String cle, final Object... args)
    {
        final int n = args.length > 0 && args[0] instanceof Number number ? number.intValue() : -1;
        return switch (cle)
        {
            case TROP_PRES_SPAWN -> n > 0 ? "Trop près du point de départ du monde : va au moins " + n + " blocs plus loin."
                                          : "Trop près du point de départ du monde : va plus loin.";
            case TROP_LOIN_SPAWN -> n > 0 ? "Trop loin du point de départ du monde : reviens d'au moins " + n + " blocs."
                                          : "Trop loin du point de départ du monde : rapproche-toi.";
            case TROP_PRES_VILLE -> n > 0 ? "Une autre ville est trop proche : laisse au moins " + n * CHUNK + " blocs entre vous."
                                          : "Une autre ville est trop proche : éloigne-toi.";
            // Ours (colony.Fondation): the blocks still missing
            case FondationLimites.CLE_CITE -> n > 0 ? FondationLimites.Refus.phrase(FondationLimites.Regle.CITE, n)
                                                    : "Trop près de la cité impériale : éloigne-toi encore.";
            case FondationLimites.CLE_VILLE -> n > 0 ? FondationLimites.Refus.phrase(FondationLimites.Regle.VILLE, n)
                                                     : "Trop près d'une autre ville : éloigne-toi encore.";
            case FondationLimites.CLE_ROYAUME -> n > 0 ? FondationLimites.Refus.phrase(FondationLimites.Regle.ROYAUME, n)
                                                       : "Trop loin de la cité impériale : rapproche-toi.";
            default -> "Impossible de fonder une ville ici : essaie un autre endroit.";
        };
    }
}
