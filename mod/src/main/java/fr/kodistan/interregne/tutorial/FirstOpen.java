package fr.kodistan.interregne.tutorial;

import java.util.List;

/**
 * Ids of the first-open tutorials: the first time a player opens one of these systems, a short guide shows how to use it,
 * and never again once seen (saved per player in {@link TutorialData}). The Table de Liaison is not here: its branch is not
 * on main (fiche tutoriel-1).
 * <p>
 * The walkthroughs of tutoriel-1b that happen once (the common visit of a hut's window, each building's own window) are
 * saved the same way: the server ignores a « seen » whose id is not here, so every one of them must be listed, or it would
 * come back at each restart of the client.
 */
public final class FirstOpen
{
    /**
     * The build catalogue and the build mode: placing a building.
     */
    public static final String CATALOGUE = "catalogue";
    /**
     * The town hall's hub: its pages and the Intendance.
     */
    public static final String HUB = "hub";
    /**
     * The skill tree (key K).
     */
    public static final String ARBRE = "arbre";
    /**
     * The Hôtel des ventes.
     */
    public static final String HDV = "hdv";
    /**
     * Any shop of the city, once.
     */
    public static final String BOUTIQUE = "boutique";

    /**
     * The build mode, first time: controls, the ghost and its green door arrow, Reprendre / Valider.
     */
    public static final String CONSTRUCTION = "construction";
    /**
     * Any hut's window, first time: its pages, tools, level column, « Réparer, démolir… ».
     */
    public static final String HUTTE = "hutte";
    /**
     * The warehouse's window: racks, search bar, « Tout ranger ».
     */
    public static final String ENTREPOT = "entrepot";
    /**
     * The Académie de combat's window: places, recruits, price in the button.
     */
    public static final String GARNISON = "garnison";
    /**
     * Our own buildings' windows, each once.
     */
    public static final String DEPOT = "depot";
    public static final String MINE = "mine";
    public static final String BANQUE = "banque";
    public static final String RELAIS = "relais";
    public static final String CASERNE = "caserne";
    public static final String TOUR = "tour";
    public static final String TAVERNE = "taverne";

    public static final List<String> ALL = List.of(CATALOGUE, HUB, ARBRE, HDV, BOUTIQUE,
      CONSTRUCTION, HUTTE, ENTREPOT, GARNISON, DEPOT, MINE, BANQUE, RELAIS, CASERNE, TOUR, TAVERNE);

    private FirstOpen()
    {
    }

    public static boolean isKnown(final String id)
    {
        return ALL.contains(id);
    }
}
