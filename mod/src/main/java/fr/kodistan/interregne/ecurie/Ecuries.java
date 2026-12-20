package fr.kodistan.interregne.ecurie;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The numbers of the stables (Duncan's mock-up): places, rest, care, resale. The level is the one of the player's own city's
 * stables, 0 as long as that hut does not exist: see {@link Montures#niveauEcurie}.
 */
public final class Ecuries
{
    public static final String MARCHAND = "marchand_chevaux";
    /** The stable-master, outside the stables' door: he keeps the boxes. */
    public static final String PALEFRENIER = "garde_ecuries";

    /** The level of the city's stables that opens each place: three for everybody, eight at the most. */
    private static final int[] PLACE = {0, 0, 0, 2, 3, 4, 5, 5};

    /** Seconds a wounded horse rests, by level. */
    private static final int[] REPOS = {600, 480, 420, 360, 300, 240};

    public static final int PLACES_MAX    = PLACE.length;
    public static final int NIVEAU_MAX    = REPOS.length - 1;
    public static final int SOIN          = 100;
    public static final int NIVEAU_FERRE  = 3;
    public static final int FERRE_MINUTES = 5;

    /** Horse armours and their price, "" for none, in the order of the screens. */
    public static final Map<String, Integer> ARMURES;

    static
    {
        final Map<String, Integer> armures = new LinkedHashMap<>();
        armures.put("", 0);
        armures.put("leather", 100);
        armures.put("iron", 200);
        armures.put("gold", 300);
        armures.put("diamond", 600);
        ARMURES = Collections.unmodifiableMap(armures);
    }

    private Ecuries()
    {
    }

    public static int places(final int niveau)
    {
        int n = 0;
        for (final int requis : PLACE)
        {
            n += requis <= niveau ? 1 : 0;
        }
        return n;
    }

    /** The level that opens the place of this rank. */
    public static int niveauPlace(final int rang)
    {
        return PLACE[rang];
    }

    public static int repos(final int niveau)
    {
        return REPOS[Math.max(0, Math.min(NIVEAU_MAX, niveau))];
    }

    public static int revente(final Race race)
    {
        return race.prix / 2;
    }

    /** What a purchase costs: the horse unless it is the gift, plus its armour. */
    public static int total(final Race race, final Style style, final boolean offert)
    {
        return (offert && race == Race.ISLANDAIS ? 0 : race.prix) + ARMURES.getOrDefault(style.armure(), 0);
    }

    /** What a change of look costs: a new armour, when it is not the one it already wears. */
    public static int changement(final Style avant, final Style apres)
    {
        return apres.armure().equals(avant.armure()) ? 0 : ARMURES.getOrDefault(apres.armure(), 0);
    }

    public static String duree(final long secondes)
    {
        return secondes / 60 + ":" + String.format("%02d", secondes % 60);
    }
}
