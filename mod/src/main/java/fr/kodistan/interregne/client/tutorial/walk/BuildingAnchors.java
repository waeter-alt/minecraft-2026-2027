package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.client.tutorial.Anchors;

/**
 * The tutorial targets of our buildings' own windows (conception tutoriel-1b, 2.4): {@link Anchors} reserves their
 * prefixes, the ids are here. Each is marked by its body ({@code BankBody}, {@code RelaisBody}) on the line that draws it.
 * <p>
 * The barracks, the guard tower and the tavern have no body of ours: MineColonies' window is swapped for the generic hut
 * window ({@code BOWindowMixin}, {@code WindowBarracksBuilding}, {@code WindowHutWorkerModulePlaceholder},
 * {@code WindowHutLiving}), which this task does not draw. Their walks light the generic window's own zones ({@link Anchors#HUT_BODY},
 * {@link Anchors#HUT_NAV}), so the prefixes {@link Anchors#PREFIX_CASERNE}, {@link Anchors#PREFIX_TOUR} and
 * {@link Anchors#PREFIX_TAVERNE} stay unused.
 */
public final class BuildingAnchors
{
    /** The bank's hero card: the colony's treasury against the bank's cap. */
    public static final String BANQUE_TRESOR   = Anchors.PREFIX_BANQUE + "tresor";
    /** The bank's « Verser mes … au trésor » button. */
    public static final String BANQUE_VERSER   = Anchors.PREFIX_BANQUE + "verser";
    /** The Relais' hero card: the contracts under way against its capacity. */
    public static final String RELAIS_CONTRATS = Anchors.PREFIX_RELAIS + "contrats";
    /** The Relais' « Carte du royaume » button. */
    public static final String RELAIS_CARTE    = Anchors.PREFIX_RELAIS + "carte";

    private BuildingAnchors()
    {
    }
}
