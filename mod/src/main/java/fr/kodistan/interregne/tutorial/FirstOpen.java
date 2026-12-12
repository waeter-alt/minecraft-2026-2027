package fr.kodistan.interregne.tutorial;

import java.util.List;

/**
 * Ids of the first-open tutorials: the first time a player opens one of these systems, a short guide shows how to use it,
 * and never again once seen (saved per player in {@link TutorialData}). The Table de Liaison is not here: its branch is not
 * on main (fiche tutoriel-1).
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

    public static final List<String> ALL = List.of(CATALOGUE, HUB, ARBRE, HDV, BOUTIQUE);

    private FirstOpen()
    {
    }

    public static boolean isKnown(final String id)
    {
        return ALL.contains(id);
    }
}
