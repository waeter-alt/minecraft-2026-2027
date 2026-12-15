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
 * The guided course of a new colony, in the fixed order of conception tutoriel-1b (2.5): its steps, and the pure arithmetic
 * of where a player stands. No MineColonies class here, so JUnit can test every rule.
 * <p>
 * A step has an objective of the colony (built once for everyone: a building at a level, a number of buildings placed, or a
 * first action) and/or a visit of the player (each member does his own). It is done for a player when both are done; his
 * current step is the first one not done. An objective reached early is simply found done when the guiding gets there.
 * <p>
 * A visit is the player opening the window of a building of the step's type himself (clic on its hut block) and reading its
 * walkthrough: never before the objective is reached, so nothing is shown while the site is still running (Duncan's point 4).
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
         * A first action of the colony (Récolte at the Dépôt, Filons at the Mine, first recruit at the Académie de combat),
         * reported by its own hook.
         */
        ACTION
    }

    /**
     * One step.
     *
     * @param id            stable id, saved in {@link TutorialData}
     * @param chapitre      its chapter
     * @param kind          its colony objective
     * @param building      MineColonies building id ("warehouse", "cook"…) for {@link Kind#BUILDING}, else null
     * @param level         level to reach for {@link Kind#BUILDING}, else 0
     * @param visit         whether each player must also make the visit of this step
     * @param count         buildings of the type the objective asks; above 1, they only need to be placed (site finished or
     *                      not), and {@code level} is not asked (Duncan's point 10: 5 habitations)
     * @param visitBuilding the building type whose window gives the visit (the step's own building, the Dépôt for the
     *                      Récolte…), or null for a visit tied to no building ({@code fin})
     */
    public record Etape(String id, Chapitre chapitre, Kind kind, @Nullable String building, int level, boolean visit, int count,
                        @Nullable String visitBuilding)
    {
        public boolean hasObjective()
        {
            return kind != Kind.NONE;
        }

        /**
         * Whether the objective counts buildings placed rather than one building at a level.
         */
        public boolean counts()
        {
            return kind == Kind.BUILDING && count > 1;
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
    public static final String TAVERNE          = "taverne";
    public static final String RELAIS           = "relais";
    public static final String CASERNE          = "caserne";
    public static final String TOUR_DE_GARDE    = "tour_de_garde";
    public static final String ACADEMIE         = "academie";
    public static final String RECRUTEMENT      = "recrutement";
    public static final String FIN              = "fin";

    /**
     * Habitations the course asks (Duncan's point 10): placed, site finished or not.
     */
    public static final int HABITATIONS = 5;

    private static final List<Etape> STEPS = new ArrayList<>();
    private static final Map<String, Etape> BY_ID = new LinkedHashMap<>();

    static
    {
        // The town hall's own window is the hub (step 2): no visit here, the hub is opened once the site is finished
        add(new Etape(HOTEL_DE_VILLE, Chapitre.COLONIE, Kind.BUILDING, "townhall", 1, false, 1, null));
        add(new Etape(HUB, Chapitre.COLONIE, Kind.NONE, null, 0, true, 1, "townhall"));
        building(ENTREPOT, "warehouse");
        building(DEPOT, "depot_regional");
        // The Récolte: whoever cashes the reserve also made the visit; a 2nd player only opens the Dépôt's window
        action(RECOLTE, "depot_regional");
        // The Banque before the Mine: the Mine's Ramasser button is greyed without a bank
        building(BANQUE, "banque_regionale");
        building(MINE, "mine_couronnes");
        action(FILONS, "mine_couronnes");
        add(new Etape(RESIDENCE, Chapitre.COLONIE, Kind.BUILDING, "residence", 1, true, HABITATIONS, "residence"));
        building(RESTAURANT, "cook");
        building(FERME, "farmer");
        building(BUCHERON, "lumberjack");
        building(POULAILLER, "chickenherder");
        // The action is in the hub (Améliorer): no visit of its own
        add(new Etape(HOTEL_DE_VILLE_2, Chapitre.COLONIE, Kind.BUILDING, "townhall", 2, false, 1, null));
        // All five unlocked by the town hall's level 2 (BuildingUnlocks): civil life first, then the army in the order the
        // recruiting needs it (places in the Caserne and the tower, the school that sells legionaries, a real recruit)
        building(TAVERNE, "tavern");
        building(RELAIS, "relais_commercial");
        building(CASERNE, "barracks");
        building(TOUR_DE_GARDE, "guardtower");
        building(ACADEMIE, "combatacademy");
        // A 2nd player's visit is opening the Académie: he is never made to buy a second legionary from the treasury
        action(RECRUTEMENT, "combatacademy");
        add(new Etape(FIN, Chapitre.COLONIE, Kind.NONE, null, 0, true, 1, null));
    }

    private Parcours()
    {
    }

    private static void building(final String id, final String building)
    {
        add(new Etape(id, Chapitre.COLONIE, Kind.BUILDING, building, 1, true, 1, building));
    }

    private static void action(final String id, final String visitBuilding)
    {
        add(new Etape(id, Chapitre.COLONIE, Kind.ACTION, null, 0, true, 1, visitBuilding));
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
     * Position of a step, from 1, among all steps ("Étape n/21"); 0 for an unknown id.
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
     * Whether the server accepts this visit from the player. Only the current step's visit counts, so a forged packet cannot
     * skip steps, and only once the step's objective is reached: no window is shown while its site is still running
     * (Duncan's point 4). For a second player the objective is usually already reached, so his visit (opening any building of
     * the type, or the Académie for the recruiting) is accepted without doing the action again.
     */
    public static boolean acceptsVisit(final String stepId, final Set<String> objectifs, final Set<String> visites)
    {
        final Etape etape = BY_ID.get(stepId);
        if (etape == null || !etape.visit() || visites.contains(stepId))
        {
            return false;
        }
        final Etape current = current(objectifs, visites);
        return current == etape && (!etape.hasObjective() || objectifs.contains(stepId));
    }

    /**
     * The 1st version's signature, kept until {@code Tutorial} moves to {@link #acceptsVisit(String, Set, Set)}. The town hall
     * no longer matters: the hub is accepted only once the town hall is finished, like every other visit.
     *
     * @deprecated the hub's exception during the town hall's site is gone (conception tutoriel-1b, 2.5)
     */
    @Deprecated
    public static boolean acceptsVisit(final String stepId, final Set<String> objectifs, final Set<String> visites,
      final boolean townHallExists)
    {
        return acceptsVisit(stepId, objectifs, visites);
    }

    /**
     * Whether opening the window of a building of this type is the visit of this step: any building of the type will do (a
     * second player opens whichever habitation he likes), never another type.
     *
     * @param buildingType MineColonies building id of the window opened
     */
    public static boolean visitOpenedBy(final Etape etape, final String buildingType)
    {
        return etape.visit() && buildingType.equals(etape.visitBuilding());
    }

    /**
     * Whether the step's visit is held as done because nothing is left to visit: its objective is reached, but the colony no
     * longer has any building of the visit's type (demolished with « Réparer, démolir… »). The player is never stuck with
     * « Passer le tuto » as the only way out.
     *
     * @param buildings the colony's buildings, type id to their levels, sites at level 0 included
     */
    public static boolean visitWaived(final Etape etape, final Set<String> objectifs,
      final Map<String, ? extends Collection<Integer>> buildings)
    {
        if (!etape.visit() || etape.visitBuilding() == null || etape.hasObjective() && !objectifs.contains(etape.id()))
        {
            return false;
        }
        final Collection<Integer> levels = buildings.get(etape.visitBuilding());
        return levels == null || levels.isEmpty();
    }

    // --- Objectives and speed ---

    /**
     * The building objectives one building of this type at this level satisfies on its own: a town hall at level 2 satisfies
     * both town hall steps. A step that counts several buildings (the 5 habitations) is never satisfied by one: use
     * {@link #objectivesReachedBy(Map)} on the whole colony.
     */
    public static List<String> objectivesReachedBy(final String building, final int level)
    {
        final List<String> ids = new ArrayList<>();
        for (final Etape etape : STEPS)
        {
            if (etape.kind() == Kind.BUILDING && !etape.counts() && building.equals(etape.building()) && level >= etape.level())
            {
                ids.add(etape.id());
            }
        }
        return ids;
    }

    /**
     * The building objectives a colony's buildings meet (type id to their levels). Sites not finished yet are entries at level
     * 0: they never meet a level, but they count among the buildings placed (5 habitations, site finished or not).
     */
    public static Set<String> objectivesReachedBy(final Map<String, ? extends Collection<Integer>> buildings)
    {
        final Set<String> ids = new HashSet<>();
        buildings.forEach((building, levels) -> levels.forEach(level -> ids.addAll(objectivesReachedBy(building, level))));
        for (final Etape etape : STEPS)
        {
            if (etape.counts() && placed(etape, buildings) >= etape.count())
            {
                ids.add(etape.id());
            }
        }
        return ids;
    }

    /**
     * Buildings of the step's type the colony has placed, site finished or not ("Habitations posées : n / 5"); 0 for a step
     * without a building.
     */
    public static int placed(final Etape etape, final Map<String, ? extends Collection<Integer>> buildings)
    {
        if (etape.building() == null)
        {
            return 0;
        }
        final Collection<Integer> levels = buildings.get(etape.building());
        return levels == null ? 0 : levels.size();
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
