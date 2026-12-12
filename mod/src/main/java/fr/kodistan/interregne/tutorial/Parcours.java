package fr.kodistan.interregne.tutorial;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The guided course of a new colony, in the fixed order Duncan chose (fiche tutoriel-1): its steps, and the pure arithmetic
 * of where a player stands. No MineColonies class here, so JUnit can test every rule.
 * <p>
 * A step has an objective of the colony (built once for everyone: a building at a level, or a first action) and/or a visit
 * of the player (each member does his own). It is done for a player when both are done; his current step is the first one
 * not done. An objective reached early is simply found done when the guiding gets there.
 */
public final class Parcours
{
    /**
     * Chapters of the course. Only {@link #COLONIE} is filled by this chantier; the second one appends its defence and
     * attack steps after {@code fin} without touching ours.
     */
    public enum Chapitre
    {
        COLONIE, DEFENSE, ATTAQUE;

        /**
         * The chapter that follows, or null after the last.
         */
        @Nullable
        public Chapitre next()
        {
            final Chapitre[] all = values();
            return ordinal() + 1 < all.length ? all[ordinal() + 1] : null;
        }
    }

    /**
     * What a step's colony objective is.
     */
    public enum Kind
    {
        /**
         * No colony objective: only the player's visit.
         */
        NONE,
        /**
         * A building of this type reaching this level.
         */
        BUILDING,
        /**
         * A first action of the colony (Récolte at the Dépôt, Filons at the Mine), reported by its own hook.
         */
        ACTION
    }

    /**
     * One step.
     *
     * @param id       stable id, saved in {@link TutorialData}
     * @param chapitre its chapter
     * @param kind     its colony objective
     * @param building MineColonies building id ("warehouse", "cook"…) for {@link Kind#BUILDING}, else null
     * @param level    level to reach for {@link Kind#BUILDING}, else 0
     * @param visit    whether each player must also make the visit of this step
     */
    public record Etape(String id, Chapitre chapitre, Kind kind, @Nullable String building, int level, boolean visit)
    {
        public boolean hasObjective()
        {
            return kind != Kind.NONE;
        }
    }

    /**
     * A (building, level) still sped up for a colony.
     */
    public record Cible(String building, int level)
    {
    }

    public static final String HOTEL_DE_VILLE   = "hotel_de_ville";
    public static final String HUB              = "hub";
    public static final String ENTREPOT         = "entrepot";
    public static final String DEPOT            = "depot";
    public static final String RECOLTE          = "recolte";
    public static final String BANQUE           = "banque";
    public static final String MINE             = "mine";
    public static final String FILONS           = "filons";
    public static final String RESIDENCE        = "residence";
    public static final String RESTAURANT       = "restaurant";
    public static final String FERME            = "ferme";
    public static final String BUCHERON         = "bucheron";
    public static final String POULAILLER       = "poulailler";
    public static final String HOTEL_DE_VILLE_2 = "hotel_de_ville_2";
    public static final String FIN              = "fin";

    private static final List<Etape> STEPS = new ArrayList<>();
    private static final Map<String, Etape> BY_ID = new LinkedHashMap<>();

    static
    {
        building(HOTEL_DE_VILLE, "townhall", 1);
        visit(HUB);
        building(ENTREPOT, "warehouse", 1);
        building(DEPOT, "depot_regional", 1);
        // The Récolte: whoever cashes the reserve also made the visit; a 2nd player only opens the Dépôt's window
        add(new Etape(RECOLTE, Chapitre.COLONIE, Kind.ACTION, null, 0, true));
        // The Banque before the Mine: the Mine's Ramasser button is greyed without a bank
        building(BANQUE, "banque_regionale", 1);
        building(MINE, "mine_couronnes", 1);
        add(new Etape(FILONS, Chapitre.COLONIE, Kind.ACTION, null, 0, true));
        building(RESIDENCE, "residence", 1);
        building(RESTAURANT, "cook", 1);
        building(FERME, "farmer", 1);
        building(BUCHERON, "lumberjack", 1);
        building(POULAILLER, "chickenherder", 1);
        building(HOTEL_DE_VILLE_2, "townhall", 2);
        visit(FIN);
    }

    private Parcours()
    {
    }

    private static void building(final String id, final String building, final int level)
    {
        add(new Etape(id, Chapitre.COLONIE, Kind.BUILDING, building, level, false));
    }

    private static void visit(final String id)
    {
        add(new Etape(id, Chapitre.COLONIE, Kind.NONE, null, 0, true));
    }

    private static void add(final Etape etape)
    {
        if (BY_ID.putIfAbsent(etape.id(), etape) != null)
        {
            throw new IllegalStateException("Étape du tutoriel en double : " + etape.id());
        }
        STEPS.add(etape);
    }

    // --- The table ---

    /**
     * Every step, in order, all chapters.
     */
    public static List<Etape> steps()
    {
        return List.copyOf(STEPS);
    }

    /**
     * The steps of one chapter, in order.
     */
    public static List<Etape> steps(final Chapitre chapitre)
    {
        return STEPS.stream().filter(e -> e.chapitre() == chapitre).toList();
    }

    @Nullable
    public static Etape byId(final String id)
    {
        return BY_ID.get(id);
    }

    /**
     * Position of a step, from 1, among all steps ("Étape n/15"); 0 for an unknown id.
     */
    public static int number(final String id)
    {
        final Etape etape = BY_ID.get(id);
        return etape == null ? 0 : STEPS.indexOf(etape) + 1;
    }

    public static int count()
    {
        return STEPS.size();
    }

    // --- Where a player stands ---

    /**
     * Whether a step is done for a player: the colony's objective reached and his own visit made.
     *
     * @param objectifs the colony's objectives reached (step ids)
     * @param visites   the player's visits (step ids)
     */
    public static boolean done(final Etape etape, final Set<String> objectifs, final Set<String> visites)
    {
        return (!etape.hasObjective() || objectifs.contains(etape.id())) && (!etape.visit() || visites.contains(etape.id()));
    }

    /**
     * The player's current step, or null once the whole course is done. A player without a colony passes an empty set of
     * objectives: he is at the first step.
     */
    @Nullable
    public static Etape current(final Set<String> objectifs, final Set<String> visites)
    {
        for (final Etape etape : STEPS)
        {
            if (!done(etape, objectifs, visites))
            {
                return etape;
            }
        }
        return null;
    }

    /**
     * Whether the colony's objectives are all reached: nothing more is sped up, and only visits remain.
     */
    public static boolean objectivesDone(final Set<String> objectifs)
    {
        return STEPS.stream().filter(Etape::hasObjective).allMatch(e -> objectifs.contains(e.id()));
    }

    /**
     * Whether the server accepts this visit from the player. Only the current step's visit counts, so a forged packet
     * cannot skip steps; the one exception is the hub, opened by the founding itself while the town hall is being built
     * (conception 2.6).
     *
     * @param townHallExists whether the town hall of his colony is placed (under construction or built)
     */
    public static boolean acceptsVisit(final String stepId, final Set<String> objectifs, final Set<String> visites,
      final boolean townHallExists)
    {
        final Etape etape = BY_ID.get(stepId);
        if (etape == null || !etape.visit() || visites.contains(stepId))
        {
            return false;
        }
        final Etape current = current(objectifs, visites);
        if (current == null)
        {
            return false;
        }
        if (current.id().equals(stepId))
        {
            return true;
        }
        return HUB.equals(stepId) && HOTEL_DE_VILLE.equals(current.id()) && townHallExists;
    }

    // --- Objectives and speed ---

    /**
     * The building objectives a building of this type at this level satisfies: a town hall at level 2 satisfies both town
     * hall steps.
     */
    public static List<String> objectivesReachedBy(final String building, final int level)
    {
        final List<String> ids = new ArrayList<>();
        for (final Etape etape : STEPS)
        {
            if (etape.kind() == Kind.BUILDING && building.equals(etape.building()) && level >= etape.level())
            {
                ids.add(etape.id());
            }
        }
        return ids;
    }

    /**
     * The objectives already met by a colony's existing buildings (type id to its levels), read the first time the server
     * meets a colony.
     */
    public static Set<String> objectivesReachedBy(final Map<String, ? extends Collection<Integer>> buildings)
    {
        final Set<String> ids = new HashSet<>();
        buildings.forEach((building, levels) -> levels.forEach(level -> ids.addAll(objectivesReachedBy(building, level))));
        return ids;
    }

    /**
     * The (building, level) still sped up: every building objective of the course not reached yet. Empty once all are.
     */
    public static List<Cible> accelerated(final Set<String> objectifs)
    {
        final List<Cible> cibles = new ArrayList<>();
        for (final Etape etape : STEPS)
        {
            if (etape.kind() == Kind.BUILDING && !objectifs.contains(etape.id()))
            {
                cibles.add(new Cible(etape.building(), etape.level()));
            }
        }
        return cibles;
    }

    /**
     * Whether building this type to this level is sped up for a colony with these objectives reached. A second warehouse,
     * or a warehouse at level 2, is not.
     */
    public static boolean isAccelerated(final Set<String> objectifs, final String building, final int level)
    {
        return accelerated(objectifs).contains(new Cible(building, level));
    }
}
