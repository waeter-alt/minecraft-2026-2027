package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.dev.TutoShots;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The tutorial's three pauses that explain what the player has just done for the first time (Duncan, 2026-12-26): the mine
 * after its first gold, the crates after the first harvest, upgrading after the first building upgraded. Here their texts and
 * their rules; {@link ExplicationScreen} draws them, {@link Visite} says when the moment is quiet, as for the counters.
 * <p>
 * Each opens by itself once per player (the server remembers it, as any tip), holds no objective and pays nothing. Two pauses,
 * the visit of the counters included, are never less than {@link #ECART} apart.
 */
public enum Explication
{
    MINE("pause.mine", "Ta mine", "Revoir la mine", Parcours.OR, 2),
    CAISSES("pause.caisses", "Les caisses", "Revoir les caisses", Parcours.CAISSES, 3),
    AMELIORER("pause.ameliorer", "Améliorer", "Revoir l'amélioration", Parcours.AMELIORER, 2);

    /** From the end of a pause (or the arrival in the world) to the next one, ms: the time of a task or two. */
    static final long ECART = 60_000;

    /** The light's turn over the five crates, ms, and how many times it goes round before the last one. */
    static final long TOUR_MS = 2600;
    private static final int TOURS = 3;

    /** The last pause closed, read or cut by a blow, and when. */
    @Nullable
    private static String derniere;
    private static long quand;

    private final String id;
    private final String titre;
    private final String revoir;
    private final String objectif;
    private final int nombre;

    Explication(final String id, final String titre, final String revoir, final String objectif, final int nombre)
    {
        this.id = id;
        this.titre = titre;
        this.revoir = revoir;
        this.objectif = objectif;
        this.nombre = nombre;
    }

    /** The tip id the server remembers ({@code TutorialData}): seen to the end, or passed. */
    public String id()
    {
        return id;
    }

    public String titre()
    {
        return titre;
    }

    /** Its button on the hub's « Tutoriel » page. */
    public String revoir()
    {
        return revoir;
    }

    public int nombre()
    {
        return nombre;
    }

    /**
     * What each bubble says.
     *
     * @param region the crate the town produces
     */
    public List<String> textes(@Nullable final Crate region)
    {
        return switch (this)
        {
            case MINE -> List.of("Elle produit de l'or toute seule. Pleine, elle s'arrête : reviens ramasser l'or.",
              "Si elle tombe pendant un assaut, l'ennemi prend tout l'or resté dedans.");
            case CAISSES -> List.of("Ta ville produit " + ("des " + (region == null ? "caisses" : region.pluralName())).replace(' ', '\u00A0') + " !",
              "Dès le niveau 2, tes bâtiments en demandent d'autres. Échange avec les autres villes, ou achète aux Entrepôts de la Couronne.",
              "Réserve pleine, la production s'arrête. Si le dépôt tombe pendant un assaut, l'ennemi l'emporte.");
            case AMELIORER -> List.of("Un bâtiment amélioré donne plus : plus de lits, plus de récoltes, plus d'or gardé.",
              "Aucun bâtiment ne dépasse le niveau de l'hôtel de ville. L'améliorer débloque aussi de nouveaux bâtiments.");
        };
    }

    /** What it explains has happened in this state. */
    boolean due(final Parcours.Etat etat, @Nullable final Crate region)
    {
        return switch (this)
        {
            case MINE -> etat.actions().contains(Parcours.FILONS);
            case CAISSES -> etat.actions().contains(Parcours.RECOLTE) && region != null;
            case AMELIORER -> etat.payes().contains(Parcours.AMELIORER);
        };
    }

    boolean due()
    {
        return due(ClientTutorial.etat(), ClientTutorial.region());
    }

    /** One of them is still to come for this player, now or later. */
    static boolean reste()
    {
        for (final Explication each : values())
        {
            if (!ClientTutorial.vu(each.id))
            {
                return true;
            }
        }
        return false;
    }

    /** The objectives whose success is followed by a pause not seen yet: the new task waits for it ({@code ConsigneSuite}). */
    static Set<String> attendues()
    {
        final Set<String> objectifs = new HashSet<>();
        for (final Explication each : values())
        {
            if (!TutoShots.enCours() && !ClientTutorial.vu(each.id) && !tropTot(each.id, net.minecraft.Util.getMillis()))
            {
                objectifs.add(each.objectif);
            }
        }
        return objectifs;
    }

    // --- Never two in a row ---

    /** This pause just closed (« » for the arrival in the world): the others wait. */
    static void fermee(final String id, final long maintenant)
    {
        derniere = id;
        quand = maintenant;
    }

    /** Another pause closed too lately. The one a blow cut comes back without waiting. */
    static boolean tropTot(final String id, final long maintenant)
    {
        return derniere != null && !derniere.equals(id) && maintenant - quand < ECART;
    }

    static void oublier()
    {
        derniere = null;
        for (final Explication each : values())
        {
            ExplicationScreen.position(each).recommencer();
        }
    }

    // --- Drawings ---

    /**
     * Which of the five crates is lit {@code t} ms after the bubble came: the light turns, slows down and stops on the town's.
     */
    static int allumee(final long t, final int cible, final int total)
    {
        final int dernier = TOURS * total + cible;
        final double p = Math.min(1, Math.max(0, t / (double) TOUR_MS));
        return (int) Math.floor(dernier * (1 - (1 - p) * (1 - p) * (1 - p)) + (p >= 1 ? 0.5 : 0)) % total;
    }

    /** The lowest of the three levels the last bubble shows: up to one above the town hall's, 3 at least. */
    static int premierNiveau(final int hotel)
    {
        return Math.min(5, Math.max(3, hotel + 1)) - 2;
    }
}
