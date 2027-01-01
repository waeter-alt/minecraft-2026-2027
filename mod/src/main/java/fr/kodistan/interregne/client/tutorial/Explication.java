package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.dev.TutoShots;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The tutorial's pauses that explain what the player has just done for the first time (Duncan, 2026-12-26 and 28): the mine
 * after its first gold, the depot as soon as it stands, upgrading after the first building upgraded, what a war brings in
 * before his first attack, the war once his troops have set off, the relay and the kitchen as soon as they stand, the caravans when the first one leaves. Here their texts and their rules; {@link ExplicationScreen} draws them, {@link Visite} says when the moment is
 * quiet, as for the counters.
 * <p>
 * Each opens by itself once per player (the server remembers it, as any tip), holds no objective and pays nothing. The mine,
 * upgrading and the visit of the counters come {@link #ECART} at least after another pause; the depot and the two of the war never wait
 * for it, they would come too late. One the war overtakes is given up ({@link #abandonnee}): it never comes out after the
 * battle, and stays to read on the hub's « Tutoriel » page. The relay, the caravans and the kitchen wait for nothing but a
 * quiet moment, in the war act too, and are never given up: due as long as the town is what they tell, nothing loses them.
 */
public enum Explication
{
    MINE("pause.mine", "Ta mine", "Revoir la mine", Parcours.OR, 2),
    DEPOT("pause.depot", "Le dépôt", "Revoir le dépôt", null, 1),
    AMELIORER("pause.ameliorer", "Améliorer", "Revoir l'amélioration", Parcours.AMELIORER, 2),
    BUTIN("pause.butin", "La guerre", "Revoir le butin", Parcours.DEFENSE, 1),
    GUERRE("pause.guerre", "La guerre", "Revoir la guerre", null, 1),
    RELAIS("pause.relais", "Le relais", "Revoir le relais", null, 1),
    CARAVANES("pause.caravanes", "Les caravanes", "Revoir les caravanes", null, 1),
    CUISINE("pause.cuisine", "La cuisine", "Revoir la cuisine", null, 1);

    /** « Les caravanes » opens over the relay's window when the caravan leaves this long after the click at most, ms. */
    static final long ENVOI_MS = 5000;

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
    /** The objective whose success it follows, or null when it follows something else. */
    @Nullable
    private final String objectif;
    private final int nombre;

    Explication(final String id, final String titre, final String revoir, @Nullable final String objectif, final int nombre)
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

    /** One page, laid out for itself, rather than a drawing and a text per bubble. */
    boolean page()
    {
        return this != MINE && this != AMELIORER;
    }

    /** What each bubble says; empty for a {@link #page}. */
    public List<String> textes()
    {
        return switch (this)
        {
            case MINE -> List.of("Elle produit des couronnes toute seule. Pleine, elle s'arrête : reviens les ramasser.",
              "Si elle tombe pendant un assaut, l'ennemi prend toutes les couronnes restées dedans.");
            case AMELIORER -> List.of("Un bâtiment amélioré donne plus : plus de lits, plus de récoltes, plus de couronnes gardées.",
              "Aucun bâtiment ne dépasse le niveau de l'hôtel de ville. L'améliorer débloque aussi de nouveaux bâtiments.");
            case DEPOT, BUTIN, GUERRE, RELAIS, CARAVANES, CUISINE -> List.of();
        };
    }

    /**
     * What the pages of the relay, the caravans and the kitchen say under their announce, an icon to each: the lines as the
     * mock-ups cut them, {@code **bold**}. Empty for the others.
     *
     * @param routeOuverte the Imperial road is open: nothing left to begin with
     */
    List<List<String>> blocs(final boolean routeOuverte)
    {
        final List<String> echange = List.of("**Échange** tes caisses", "avec les villes alliées.");
        final List<String> empire = List.of("**Achète et vends** à l'Empire,", "même loin de la cité.");
        return switch (this)
        {
            case RELAIS -> routeOuverte ? List.of(echange, empire) : List.of(echange, empire, List.of("Commence par ouvrir", "la route impériale."));
            case CARAVANES -> List.of(List.of("Si tu es en guerre contre un joueur,", "il peut la **piller**."),
              List.of("**Accompagne-la** pour la défendre."), List.of("**Pille** aussi les siennes !"));
            case CUISINE -> List.of(List.of("**Choisis** les plats à cuisiner", "avec les réserves de l'entrepôt."),
              List.of("Ils s'ajoutent **tout seuls**", "au menu du restaurant."), List.of("Des repas **variés** rendent", "tes habitants plus heureux."));
            case MINE, DEPOT, AMELIORER, BUTIN, GUERRE -> List.of();
        };
    }

    /** What its last button says. */
    String bouton()
    {
        return this == CUISINE ? "Choisir un plat" : Bulle.COMPRIS;
    }

    /**
     * The lines a {@link #page} announces.
     *
     * @param region the crate the town produces
     * @param rivale the rival town's name, empty when it is not known any more
     */
    List<String> annonce(@Nullable final Crate region, final String rivale)
    {
        return switch (this)
        {
            case DEPOT -> List.of("Ton dépôt produit", "des " + (region == null ? "caisses" : region.pluralName()) + " !");
            case BUTIN -> List.of("Pille la ville ennemie !");
            case GUERRE -> List.of("Prends l'hôtel de ville", rivale.isBlank() ? "ennemi !" : de(rivale.strip()) + " !");
            case RELAIS -> List.of("Ton relais envoie", "des caravanes !");
            case CARAVANES -> List.of("Ta caravane est en route !");
            case CUISINE -> List.of("Ta cuisine prépare de vrais plats !");
            case MINE, AMELIORER -> List.of();
        };
    }

    /**
     * What « Pille la ville ennemie ! » says under each of its three drawings.
     *
     * @param depot the rival has a Dépôt to destroy; without one its crates come with the victory
     * @param couronnes what an earlier attack has left to take, and {@code caisses}
     */
    static List<List<String>> gains(final boolean depot, final int couronnes, final int caisses)
    {
        final List<String> victoire = List.of("Gagne la guerre", "pour en recevoir.");
        final List<String> prises = List.of("Tu les as", "déjà prises.");
        return List.of(couronnes > 0 ? List.of("Chaque bâtiment", "détruit en rapporte.") : prises,
          caisses <= 0 ? prises : depot ? List.of("Détruis son dépôt", "pour les prendre.") : victoire, victoire);
    }

    /** « de Grisemont », « d'Aubrac ». */
    static String de(final String ville)
    {
        final String nu = Normalizer.normalize(ville, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return (nu.matches("([aeiou\u0153\u00e6]|y[^aeiou]).*") ? "d'" : "de ") + ville;
    }

    /** It may open by itself in this state: what it explains has happened, and for the war, is still going on. */
    boolean due(final Parcours.Etat etat, @Nullable final Crate region)
    {
        return switch (this)
        {
            case MINE -> etat.actions().contains(Parcours.FILONS);
            // A site counts as level 0
            case DEPOT -> etat.niveau("depot_regional") >= 1 && region != null;
            case AMELIORER -> etat.payes().contains(Parcours.AMELIORER);
            // The player's own attack only: it speaks of the town to take and of the banner he comes back to
            case GUERRE -> etat.actions().contains(Parcours.ATTAQUE) && !gagnee(etat);
            // Before he attacks: it says why he would
            case BUTIN -> etat.actions().contains(Parcours.REPOUSSE) && !etat.actions().contains(Parcours.ATTAQUE) && !gagnee(etat);
            case RELAIS -> etat.niveau("relais_commercial") >= 1;
            // The town's, whoever of its members sent it
            case CARAVANES -> etat.actions().contains(Parcours.CARAVANE);
            case CUISINE -> etat.niveau("kitchen") >= 1;
        };
    }

    boolean due()
    {
        return due(ClientTutorial.etat(), ClientTutorial.region());
    }

    /**
     * Its button is on the « Tutoriel » page: its moment has come, or gone, whether it ever opened or not.
     *
     * @param vu this player saw it, or it was given up
     */
    boolean lisible(final Parcours.Etat etat, @Nullable final Crate region, final boolean vu)
    {
        return switch (this)
        {
            case MINE, AMELIORER, RELAIS, CARAVANES, CUISINE -> vu || due(etat, region);
            // A depot in ruins, or gone, was built all the same
            case DEPOT -> region != null && (vu || due(etat, region) || etat.payes().contains(Parcours.CAISSES));
            case GUERRE -> vu || due(etat, region) || gagnee(etat);
            case BUTIN -> vu || etat.actions().contains(Parcours.REPOUSSE) || gagnee(etat);
        };
    }

    boolean lisible()
    {
        return lisible(ClientTutorial.etat(), ClientTutorial.region(), ClientTutorial.vu(id));
    }

    /** The rival town is taken, or its objective paid whatever the way. */
    private static boolean gagnee(final Parcours.Etat etat)
    {
        return etat.actions().contains(Parcours.CONQUETE) || etat.payes().contains(Parcours.VENGEANCE);
    }

    /**
     * Its time is over: it must not open by itself any more.
     *
     * @param guerre an assault runs, or the war act is followed ({@link Visite#guerre})
     */
    boolean abandonnee(final Parcours.Etat etat, @Nullable final Crate region, final boolean guerre)
    {
        return switch (this)
        {
            case BUTIN, GUERRE -> gagnee(etat);
            case RELAIS, CARAVANES, CUISINE -> false;
            case MINE, DEPOT, AMELIORER -> guerre && due(etat, region);
        };
    }

    /**
     * Something of the tutorial holds it back for now. The war's two come in the middle of its act and the depot right after it is
     * built, whatever closed just before; so do the relay, the caravans and the kitchen, in the war act included.
     */
    boolean retenue(@Nullable final Parcours.Objectif suivi, final long maintenant)
    {
        return switch (this)
        {
            case BUTIN, GUERRE, RELAIS, CARAVANES, CUISINE -> false;
            case DEPOT -> Visite.attend(false, suivi);
            case MINE, AMELIORER -> Visite.attend(false, suivi) || tropTot(id, maintenant);
        };
    }

    /**
     * « Les caravanes » opens at once, over the relay's window: for the one who has just sent the caravan, his window still
     * open. Everyone else, and he too when it comes too late, reads it at the next quiet moment.
     *
     * @param envoi         when he clicked, 0 for never
     * @param relaisOuvert  the relay's window is on screen
     */
    static boolean surLeRelais(final Visite.Moment moment, final long envoi, final long maintenant, final boolean relaisOuvert)
    {
        return relaisOuvert && envoi > 0 && maintenant - envoi < ENVOI_MS && moment.due() && !moment.danger();
    }

    /** One of them is still to come for this player, now or later. */
    static boolean reste()
    {
        return reste(ClientTutorial::vu);
    }

    static boolean reste(final Predicate<String> vu)
    {
        for (final Explication each : values())
        {
            if (!vu.test(each.id))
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
            if (each.objectif != null && !TutoShots.enCours() && !ClientTutorial.vu(each.id) && (each == BUTIN || !tropTot(each.id, net.minecraft.Util.getMillis())))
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
     * Which of the five crates is lit {@code t} ms after the page came: the light turns, slows down and stops on the town's.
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
