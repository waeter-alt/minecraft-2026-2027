package fr.kodistan.interregne.garrison;

import java.util.Set;

/**
 * The guard tower and the barracks shoot arrows by themselves at the foes in range ({@link TourelleTirs}). Every tuning value
 * is here, and nowhere else; whether a guard must live there for the turret to shoot is the server config
 * ({@code tourelles.gardeRequise}).
 *
 * <p>Balance: an assault troop has about 10 to 15 health (MineColonies' raider health, see {@code RaiderMobUtils}) and an
 * archère guard's arrow deals 6 to 12. A level 1 turret is a nuisance (a troop falls in about 20 s if it stays in range), a level
 * 5 turret is worth one good archère, plus the fire. An assault lasts 8 to 12 minutes: the turrets thin the troops that linger
 * at the walls, they don't stop an assault alone. Every value below is a default waiting for Duncan's word after a playtest.
 *
 * <p>Targeting rule ({@link #ennemi}): the turret only shoots hostile monsters, the troops of an assault on its own colony, and,
 * while that assault runs, the players of the attacking colony. Never a citizen (guards included, an ally's contingent
 * included), never a player of the colony, never a troop that attacks another colony, never a visitor while the colony is at
 * peace.
 */
public final class Tourelle
{
    /** MineColonies registry names of the buildings that shoot. */
    public static final Set<String> BATIMENTS = Set.of("guardtower", Caserne.ID);

    /** Damage of one arrow by level (1 to 5), before armour. */
    public static final int[] DEGATS = {2, 3, 4, 5, 6};
    /** Ticks between two volleys by level: 3 s at level 1, 1 s at level 5. */
    public static final int[] CADENCE_TICKS = {60, 50, 40, 30, 20};
    /** Reach in blocks, from the top of the tower. Level 5 matches the assault archers' bombard range (24). */
    public static final int[] PORTEE = {16, 18, 20, 22, 24};
    /** From this level the arrows are on fire: the target burns for 5 s (vanilla's flaming arrow), never the blocks. */
    public static final int NIVEAU_FLAMME = 5;

    /** A column of the plan this many blocks above the hut is part of a tower; lower parts (walls, roofs) are not shot from. */
    public static final int HAUTEUR_MIN_TOUR = 3;

    /** How often the server looks at the turrets, in ticks; no turret does anything between two passes. */
    public static final int PAS_TICKS = 5;
    /** A turret that found nobody looks again after this many ticks. */
    public static final int ATTENTE_SANS_CIBLE = 20;
    /** An arrow vanishes this long after it left, stuck or not (it is never saved either). */
    public static final int DUREE_VIE_FLECHE = 60;
    /**
     * Arrows in the air at once, per tower (the barracks has four, a guard tower one) and per colony. At level 5 a tower keeps
     * 3 arrows in the air (one a second, each living 3 s): the tower cap is a safety net, the colony cap is the real limit.
     */
    public static final int MAX_FLECHES_TOUR = 3;
    public static final int MAX_TOURS = 4;
    public static final int MAX_FLECHES_COLONIE = 16;
    /** A turret with no player this close sleeps: nobody would see it, and an assault always has its players around. */
    public static final int RAYON_JOUEUR = 64;
    /** Arrow speed (a full bow shoots at 3) and spread. */
    public static final float VITESSE = 2.0F;
    public static final float IMPRECISION = 1.0F;

    /** What an entity is to a turret's colony. */
    public enum Cible
    {
        /** A citizen of any colony: guards, an ally's contingent, workers. */
        CITOYEN,
        /** A player of the colony. */
        MEMBRE,
        /** A player of the colony that assaults this one, while the assault runs. */
        JOUEUR_ASSAILLANT,
        /** Any other player: a visitor, an ally, a player of an attacker while no assault runs. */
        VISITEUR,
        /** A troop of an assault on this colony. */
        TROUPE_ASSAILLANTE,
        /** A troop of an assault on another colony, or a free troop (creative). */
        TROUPE_AUTRE,
        /** A hostile monster. */
        MONSTRE,
        /** Anything else: animals, villagers, pets, armour stands. */
        NEUTRE
    }

    private Tourelle()
    {
    }

    public static boolean ennemi(final Cible cible)
    {
        return cible == Cible.MONSTRE || cible == Cible.TROUPE_ASSAILLANTE || cible == Cible.JOUEUR_ASSAILLANT;
    }

    /**
     * A player, from its memberships: one of the colony is never a foe, even if it also belongs to the attacker.
     */
    public static Cible joueur(final boolean membre, final boolean membreAssaillant, final boolean assautEnCours)
    {
        if (membre)
        {
            return Cible.MEMBRE;
        }
        return membreAssaillant && assautEnCours ? Cible.JOUEUR_ASSAILLANT : Cible.VISITEUR;
    }

    /**
     * An assault troop, from the colony it assaults (its MineColonies colony, -1 for a free troop).
     */
    public static Cible troupe(final int colonieAttaquee, final int colonie)
    {
        return colonieAttaquee >= 0 && colonieAttaquee == colonie ? Cible.TROUPE_ASSAILLANTE : Cible.TROUPE_AUTRE;
    }

    private static int index(final int niveau)
    {
        return Math.max(1, Math.min(niveau, DEGATS.length)) - 1;
    }

    /** A level 0 building (not built) never shoots. */
    public static boolean tire(final int niveau)
    {
        return niveau >= 1;
    }

    public static int degats(final int niveau)
    {
        return DEGATS[index(niveau)];
    }

    public static int cadence(final int niveau)
    {
        return CADENCE_TICKS[index(niveau)];
    }

    public static int portee(final int niveau)
    {
        return PORTEE[index(niveau)];
    }

    public static boolean enflammee(final int niveau)
    {
        return niveau >= NIVEAU_FLAMME;
    }

    /** "2,5 s" between two shots, for the hut window. */
    public static String secondes(final int niveau)
    {
        final int ticks = cadence(niveau);
        return (ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.valueOf(ticks / 20.0).replace('.', ',')) + " s";
    }

    /** "1 tir / 2,5 s". */
    public static String cadenceTexte(final int niveau)
    {
        return "1 tir / " + secondes(niveau);
    }

    /** Arrows still in the air: those shot less than {@link #DUREE_VIE_FLECHE} ticks ago. */
    public static int enVol(final long[] tirs, final long maintenant)
    {
        int count = 0;
        for (final long tir : tirs)
        {
            if (tir > 0 && maintenant - tir < DUREE_VIE_FLECHE)
            {
                count++;
            }
        }
        return count;
    }

    /** Writes a shot over the oldest one kept. */
    public static void noter(final long[] tirs, final long maintenant)
    {
        int oldest = 0;
        for (int i = 1; i < tirs.length; i++)
        {
            if (tirs[i] < tirs[oldest])
            {
                oldest = i;
            }
        }
        tirs[oldest] = maintenant;
    }
}
