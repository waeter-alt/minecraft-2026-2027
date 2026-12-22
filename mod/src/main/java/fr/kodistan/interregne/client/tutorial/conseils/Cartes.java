package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Carte;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * What the HUD card says for a state (conception tuto-refonte 3.1, 4 and 8): pure, tested by JUnit.
 * <ul>
 * <li>act 1: the objective alone, unfolded, and for a player without town « Un ami a déjà une ville ? … » (8.4);</li>
 * <li>act 2: « Passe ta ville au niveau 2 » on top, the short list (✓ done, ▶ followed, ○ to do), the followed one
 * unfolded with where to do it; « Tu as tout ! » once the crates and the Couronnes are really there (8.7);</li>
 * <li>act 3: « Défends ta ville » and its three tasks;</li>
 * <li>the end: « Et maintenant ? » and three leads;</li>
 * <li>an optional objective: « À découvrir » and its line.</li>
 * </ul>
 * Facts read from {@link Contexte#faits}: {@code peutAmeliorer} (the town hall's level 2 can be bought now).
 */
public final class Cartes
{
    public static final String AMI = "Un ami a déjà une ville ? Demande-lui de t'y ajouter.";
    /** Far enough from the city, free to look around: no hurry to take the wand out. */
    public static final String EXPLORER = "Explore et trouve un endroit qui te plaît. Puis utilise la baguette de ton inventaire pour y fonder ta ville.";
    /** Fact: the blocks the founder still has to walk away from the imperial city (colony.FondationLimites). */
    public static final String SORTIE = "sortieCite";
    /**
     * Fact: the step of the free horse (ecurie.PremierCheval: 1 talk to the dealer, 2 choose, 3 ride), while still in the city.
     * With it, {@code marchand} (« oui » when the crosshair is on him) and {@code sifflet} (the key that calls the horse).
     */
    public static final String CHEVAL = "cheval";
    public static final String CHEVAL_TITRE  = "Va chercher ton cheval";
    public static final String CHEVAL_RAISON = "Il te portera loin de la cité.";
    static final List<String> CHEVAL_TACHES = List.of("Parle au marchand de chevaux", "Choisis sa robe et son nom", "Monte en selle");
    public static final String SORTIE_RAISON = "On ne fonde pas de ville près de la cité impériale.";
    public static final String FLECHE = "Suis la flèche dorée.";
    /** Where to go when the gesture « Ouvrir » shows, or the building is right there: no arrow is drawn then. */
    public static final String CLIC = "Clic droit pour l'ouvrir.";
    /** The followed building is placed and its site still rises: nothing to open yet (naif-5b, 016). */
    public static final String CHANTIER = "Chantier en cours…";
    /** From this distance, the card offers the wand's « Ouvrir » beside the arrow (naif-4: 15 steps lost on the way). */
    public static final int LOIN_BAGUETTE = 15;
    public static final String TOUT = "Tu as tout ! Améliore ton hôtel de ville.";
    public static final String GRANDIR = "Fais grandir ta ville";
    public static final String ATTENTE = "Elle commence petite et grandit à chaque niveau.";
    /** The objectives counted in the header of act 2, and of what follows level 2. */
    static final List<String> ACTE2 = List.of(Parcours.STOCK, Parcours.BINOME, Parcours.LOGER, Parcours.CHEMINS, Parcours.OR, Parcours.NOURRIR);
    static final List<String> APRES = List.of(Parcours.DOLEANCES, Parcours.GARNISON, Parcours.MURAILLES, Parcours.CAISSES, Parcours.DECORATION);
    /** Where the binôme is invited (mock-up {@code carteTuto}). */
    public static final String MEMBRES = "Hôtel de ville › Membres";
    /** Where the grievances are settled. */
    public static final String INTENDANCE = "Hôtel de ville › Intendance";
    /** The binôme's line once done: invited, or « Je joue seul » (fact {@code seul}). */
    public static final String SEUL = "Tu joues seul";
    /** The end card's line while the player has no class yet (fact {@code classe} « non »): the K key, nothing opens by itself. */
    public static final String CLASSE = "Choisis ta classe : touche K.";
    /** The actions done from a catalogue category, and that category (label, {@code CatalogueIndex.Need} name). */
    public static final java.util.Map<String, Categorie> CATEGORIE_ACTION = java.util.Map.of(
      Parcours.CHEMIN, new Categorie("Aménagements", "GROUNDS"),
      Parcours.MURAILLE, new Categorie("Murailles", "WALLS"),
      Parcours.DECORE, new Categorie("Décoration", "DECORATION"));
    // Short, he read it in passing (naif-4); from this card on the build mode draws the neighbours' maximum level again
    // (ClientTutorial.guide), without a line to say it: nobody found them by it
    public static final List<String> FIN = List.of(
      "Vise le niveau 3.",
      "Trouve des alliés : touche G.",
      "Retourne à la cité impériale : boutiques, arène.");
    public static final String FIN_NOTE = "D'autres idées : hôtel de ville › Tutoriel.";

    /**
     * A catalogue category, for « où » : its label and its id ({@code CatalogueIndex.Need} name).
     */
    public record Categorie(String nom, String id)
    {
    }

    private Cartes()
    {
    }

    /**
     * The card for this state, or null when nothing is followed.
     *
     * @param categorie the catalogue category of a building type, or null when unknown
     */
    @Nullable
    public static Carte carte(final Contexte ctx, final Function<String, Categorie> categorie)
    {
        final Parcours.Objectif suivi = ctx.suivi();
        if (suivi == null)
        {
            return null;
        }
        if (ctx.fait(CHEVAL, null) != null)
        {
            return cheval(ctx);
        }
        if (suivi.id().equals(Parcours.FIN))
        {
            final List<Carte.Ligne> idees = new ArrayList<>();
            for (int i = 0; i < FIN.size(); i++)
            {
                idees.add(new Carte.Ligne("fin" + i, FIN.get(i), Carte.Marque.A_FAIRE, null));
            }
            // No class received yet (lot 1, ClientClasses): the key that opens its gallery, said once here, never opened for him
            if ("non".equals(ctx.fait("classe", null)))
            {
                idees.add(new Carte.Ligne("fin.classe", CLASSE, Carte.Marque.A_FAIRE, null));
            }
            return new Carte("Ta ville tient debout !", idees, new Carte.Detail("Et maintenant ?", null, List.of(), null, null), FIN_NOTE, true);
        }
        if (suivi.facultatif())
        {
            return new Carte("À découvrir", List.of(), detail(ctx, suivi, categorie), null, false);
        }
        return switch (suivi.acte())
        {
            // Spawned in the imperial city, too close to found: out by the drawbridge first (pretest-complet C)
            case FONDER -> !ctx.ville() && ctx.fait(SORTIE, null) != null ? sortie(ctx, suivi)
            // Before the town: the title, the invitation to explore and the friend's line
              : new Carte(null, List.of(), ctx.ville() ? detail(ctx, suivi, categorie)
              : new Carte.Detail(suivi.titre(), EXPLORER, List.of(), null, null), ctx.ville() ? attente(ctx, suivi) : AMI, false);
            case NIVEAU_2 -> niveau2(ctx, suivi, categorie);
            case DEFENDRE -> liste(ctx, suivi, categorie, GRANDIR, APRES, false);
            default -> new Carte(null, List.of(), detail(ctx, suivi, categorie), null, false);
        };
    }

    /**
     * The free horse, before the town: the mock-up's card ({@code maquette-achat-cheval.html}). Once bought and left at the
     * stables, the key that calls it.
     */
    private static Carte cheval(final Contexte ctx)
    {
        final int etape = ctx.nombre(CHEVAL);
        final List<Carte.Ligne> taches = new ArrayList<>();
        for (int i = 0; i < CHEVAL_TACHES.size(); i++)
        {
            final Carte.Marque marque = i + 1 < etape ? Carte.Marque.FAIT : i + 1 == etape ? Carte.Marque.SUIVI : Carte.Marque.A_FAIRE;
            taches.add(new Carte.Ligne("cheval" + i, CHEVAL_TACHES.get(i), marque, null));
        }
        final String ou = etape == CHEVAL_TACHES.size() ? "Siffle-le : touche " + ctx.fait("sifflet", "P") + "."
                            : "Aux écuries." + (ctx.oui("fleche") ? " " + FLECHE : "");
        return new Carte(null, List.of(), new Carte.Detail(CHEVAL_TITRE, CHEVAL_RAISON, taches, ou, null), null, false);
    }

    /**
     * The founder still in the imperial city's ring: the blocks left, shrinking as he walks, and the way (the arrow). Fact
     * {@code sortieCite} (blocks, &gt; 0), and {@code dansLesMurs} (« oui » while he is still inside the city's zone, before the
     * drawbridge).
     */
    private static Carte sortie(final Contexte ctx, final Parcours.Objectif suivi)
    {
        final int reste = ctx.nombre(SORTIE);
        final String ou = (ctx.oui("dansLesMurs") ? "Sors par le pont-levis, au sud, puis éloigne-toi encore de " : "Éloigne-toi encore de ")
                          + reste + (reste > 1 ? " blocs." : " bloc.") + (ctx.oui("fleche") ? " " + FLECHE : "");
        return new Carte(null, List.of(), new Carte.Detail(suivi.titre(), SORTIE_RAISON, List.of(), ou, null), AMI, false);
    }

    /**
     * While the town hall's site rises (T11): it starts small and grows at each level.
     */
    @Nullable
    private static String attente(final Contexte ctx, final Parcours.Objectif suivi)
    {
        return suivi.id().equals(Parcours.FONDER) && ctx.etat().poses("townhall") > 0 ? ATTENTE : null;
    }

    private static Carte niveau2(final Contexte ctx, final Parcours.Objectif suivi, final Function<String, Categorie> categorie)
    {
        final Parcours.Objectif but = Parcours.byId(Parcours.NIVEAU2);
        final boolean tout = ctx.oui("peutAmeliorer") && but != null && Parcours.ouvert(but, ctx.etat());
        final Carte carte = liste(ctx, suivi, categorie, but == null ? null : but.titre(), ACTE2, tout);
        if (tout)
        {
            return new Carte(carte.but(), carte.lignes(), new Carte.Detail(TOUT, null, List.of(), "Hôtel de ville › Améliorer", null), null, false, carte.avance());
        }
        return carte;
    }

    /**
     * A big goal and its objectives (T4): those done folded into the header (« 2 / 4 »), the followed one unfolded, each
     * other one on one line. « diriger » is listed in act 2 while it is still to do, not counted.
     */
    private static Carte liste(final Contexte ctx, final Parcours.Objectif suivi, final Function<String, Categorie> categorie, @Nullable final String titre,
      final List<String> ids, final boolean tout)
    {
        final List<String> montres = new ArrayList<>();
        if (ids == ACTE2)
        {
            montres.add(Parcours.DIRIGER);
        }
        montres.addAll(ids);
        final List<Carte.Ligne> lignes = new ArrayList<>();
        int faits = 0;
        for (final String id : montres)
        {
            final Parcours.Objectif o = Parcours.byId(id);
            if (o == null)
            {
                continue;
            }
            if (Parcours.fait(o, ctx.etat()))
            {
                faits += ids.contains(id) ? 1 : 0;
                // The binôme stays ticked in act 2, invited or alone (mock-up carteTuto)
                if (id.equals(Parcours.BINOME) && ids == ACTE2)
                {
                    lignes.add(new Carte.Ligne(id, ctx.oui("seul") ? SEUL : court(o), Carte.Marque.FAIT, null));
                }
                continue;
            }
            final Carte.Marque marque = o.equals(suivi) && !tout ? Carte.Marque.SUIVI : Carte.Marque.A_FAIRE;
            lignes.add(new Carte.Ligne(id, court(o), marque, compte(o, ctx.etat())));
        }
        return new Carte(titre, lignes, detail(ctx, suivi, categorie), null, false, faits + " / " + ids.size());
    }

    /**
     * The name of an objective in the list: its whole title, « Or » alone said nothing (naif-2).
     */
    static String court(final Parcours.Objectif o)
    {
        return o.titre();
    }

    @Nullable
    private static String compte(final Parcours.Objectif o, final Parcours.Etat etat)
    {
        for (final Parcours.Tache t : o.taches())
        {
            if (t.nombre() > 1 && !Parcours.tacheFaite(t, etat))
            {
                return Parcours.avancement(t, etat) + "/" + t.nombre();
            }
        }
        return null;
    }

    private static Carte.Detail detail(final Contexte ctx, final Parcours.Objectif o, final Function<String, Categorie> categorie)
    {
        final Parcours.Tache suivie = enCours(o, ctx.etat());
        final boolean chantier = suivie != null && chantier(suivie, ctx.etat());
        final List<Carte.Ligne> taches = new ArrayList<>();
        for (final Parcours.Tache t : o.taches())
        {
            final boolean fait = Parcours.tacheFaite(t, ctx.etat());
            final String compte = t.nombre() > 1 ? Parcours.avancement(t, ctx.etat()) + "/" + t.nombre() : null;
            taches.add(new Carte.Ligne(t.cle(), texte(t, ctx), fait ? Carte.Marque.FAIT : t.equals(suivie) ? Carte.Marque.SUIVI : Carte.Marque.A_FAIRE, compte));
            // The next task waits for the building: « Fais un clic droit dessus » read during the site (naif-5b, 016)
            if (chantier && t.equals(suivie))
            {
                break;
            }
        }
        String ou = null;
        String icone = null;
        if (chantier)
        {
            ou = CHANTIER;
        }
        else if (suivie != null)
        {
            switch (suivie.type())
            {
                case BATIR ->
                {
                    if (suivie.nombre() == 1 && suivie.niveau() > 1)
                    {
                        ou = suivie.cle().equals("townhall") ? "Hôtel de ville › Améliorer" : fleche(o, ctx);
                    }
                    else
                    {
                        final Categorie c = categorie.apply(suivie.cle());
                        if (c != null)
                        {
                            ou = "Catalogue › " + c.nom();
                            icone = c.id();
                        }
                    }
                }
                case OUVRIR -> ou = fleche(o, ctx);
                case ACTION ->
                {
                    final Categorie c = CATEGORIE_ACTION.get(suivie.cle());
                    if (c != null)
                    {
                        ou = "Catalogue › " + c.nom();
                        icone = c.id();
                    }
                    else
                    {
                        ou = suivie.cle().equals(Parcours.INVITATION) ? MEMBRES : suivie.cle().equals(Parcours.SOIN) ? INTENDANCE : fleche(o, ctx);
                    }
                }
            }
        }
        return new Carte.Detail(o.titre(), o.raison(), taches, ou, icone);
    }

    /**
     * Where to go for a building to open: the arrow, and from {@link #LOIN_BAGUETTE} blocks the wand's catalogue too
     * (« À 50 blocs : suis la flèche, ou ouvre-la depuis la baguette. »). Never for « diriger »: there the player learns
     * the right click on the building. Facts: {@code cible} (its type), {@code distanceCible} (blocks, as the arrow says),
     * {@code fleche} (« oui » when an arrow is drawn now; otherwise the gesture or the wall is there: {@link #CLIC}).
     */
    @Nullable
    static String fleche(final Parcours.Objectif o, final Contexte ctx)
    {
        final String cible = ctx.fait("cible", null);
        final int blocs = ctx.nombre("distanceCible");
        // The arrow's line only while an arrow (world or edge) is drawn at this frame (naif-5b, 029-033)
        if (cible == null)
        {
            return null;
        }
        if (!ctx.oui("fleche"))
        {
            return CLIC;
        }
        // Stuck (40 s without progress nor the wand), the wand's « Ouvrir » is offered whatever the distance, even for « diriger »:
        // a fenced town hall can hold the player in (tuto-refonte, hesitation 2)
        final boolean cale = ctx.oui("caleMonde");
        if (!cale && (o.id().equals(Parcours.DIRIGER) || blocs < LOIN_BAGUETTE))
        {
            return FLECHE;
        }
        return "À " + blocs + " blocs : suis la flèche, ou ouvre-" + Monde.pronom(cible) + " depuis la baguette.";
    }

    /**
     * The task to act on now: the first one not done whose building is not already placed. A site still rising does not
     * hold the card (« Catalogue › Nourriture » stayed on while the restaurant was the next to place, naif-2, 083).
     */
    @Nullable
    static Parcours.Tache enCours(final Parcours.Objectif o, final Parcours.Etat etat)
    {
        Parcours.Tache site = null;
        for (final Parcours.Tache t : o.taches())
        {
            if (Parcours.tacheFaite(t, etat))
            {
                continue;
            }
            if (chantier(t, etat))
            {
                site = site == null ? t : site;
                continue;
            }
            // Only another placement moves on: opening or using waits for the site (naif-5b, 016)
            return site == null || t.type() == Parcours.Tache.Type.BATIR ? t : site;
        }
        return site != null ? site : Parcours.tache(o, etat);
    }

    /**
     * A placement task whose buildings are all placed and not all built yet: its site rises.
     */
    static boolean chantier(final Parcours.Tache t, final Parcours.Etat etat)
    {
        return t.type() == Parcours.Tache.Type.BATIR && t.niveau() == 1 && !Parcours.tacheFaite(t, etat) && etat.poses(t.cle()) >= t.nombre();
    }

    /**
     * A task as the card writes it: the course's text, except where the game's gesture changed (8.15: a right click on the
     * building opens it) or where the order matters (8.12: the Mine needs the bank).
     */
    static String texte(final Parcours.Tache t, final Contexte ctx)
    {
        return switch (t.type())
        {
            case OUVRIR -> switch (t.cle())
            {
                case "townhall" -> "Fais un clic droit sur ton hôtel de ville";
                case "warehouse" -> "Fais un clic droit dessus : un cadeau t'attend";
                default -> t.texte();
            };
            case ACTION -> switch (t.cle())
            {
                case Parcours.FILONS -> "Ramasse l'or de la mine";
                case Parcours.RECOLTE -> "Récolte les caisses du dépôt";
                case Parcours.RECRUTEMENT -> "Recrute un légionnaire à l'académie";
                // The mock-up's step: the invitation itself is on the Membres page the « où » names
                case Parcours.INVITATION -> "Ouvre l'hôtel de ville";
                default -> t.texte();
            };
            case BATIR -> t.cle().equals("banque_regionale") && ctx.etat().poses("mine_couronnes") > 0 && ctx.etat().poses("banque_regionale") == 0
                            ? "Construis d'abord la banque" : t.texte();
        };
    }

    // --- The task of the moment (tuto-interface: one line a state, table consignes.md) ---

    public static final String CHAPITRE1 = "Fonde ta ville";
    public static final String CHAPITRE2 = "Vers le niveau 2";
    public static final String DECOUVRIR = "À découvrir";
    public static final String ET_MAINTENANT = "Et maintenant ?";
    public static final String AMELIORER = "Hôtel de ville › Améliorer";
    static final String TERRAFORMATION = "terraformation";
    /** What comes before « Améliore l'hôtel de ville » (decision 9.6), and the new step right after the paths. */
    static final List<String> AVANT_NIVEAU2 = List.of(Parcours.BINOME, Parcours.CHEMINS, TERRAFORMATION, Parcours.OR);
    private static final String BAGUETTE = "Ouvre la baguette : clic droit.";

    private record Chapitre(String nom, int faites, int total, boolean pret)
    {
    }

    /**
     * The objective the HUD follows: the course's own (Parcours.suivi), except that the town hall's upgrade only becomes the
     * task once the binôme, the paths, the terraforming and the gold are done (decision 9.6), so that being rich early does
     * not make them vanish unseen.
     */
    @Nullable
    public static Parcours.Objectif suiviEffectif(@Nullable final Parcours.Objectif suivi, final Parcours.Etat etat)
    {
        if (suivi == null || !suivi.id().equals(Parcours.NIVEAU2))
        {
            return suivi;
        }
        boolean reste = false;
        for (final String id : AVANT_NIVEAU2)
        {
            final Parcours.Objectif o = Parcours.byId(id);
            reste |= o != null && !Parcours.fait(o, etat) && !etat.payes().contains(id);
        }
        if (!reste)
        {
            return suivi;
        }
        final List<Parcours.Objectif> ouverts = Parcours.ouverts(etat);
        for (final Parcours.Objectif o : ouverts)
        {
            if (!o.facultatif() && o.acte() == Parcours.Acte.NIVEAU_2 && !o.id().equals(Parcours.NIVEAU2))
            {
                return o;
            }
        }
        for (final Parcours.Objectif o : ouverts)
        {
            if (!o.facultatif() && !o.id().equals(Parcours.NIVEAU2))
            {
                return o;
            }
        }
        return suivi;
    }

    /**
     * The task the card writes for this state, or null when nothing is followed. Facts read: {@code cheval}, {@code sifflet},
     * {@code sortieCite}, {@code dansLesMurs}, {@code horsEmpire}, {@code vise} (« nom » on the town hall's block not named
     * yet), {@code peutAmeliorer}, {@code chantierNiveau2}, {@code cible}, {@code distanceCible}, {@code classe}.
     *
     * @param categorie the catalogue category of a building type, or null when unknown
     * @param icone     the icon of a building type, of « baguette » or of « selle », or null
     */
    @Nullable
    public static Consigne consigne(final Contexte ctx, final Function<String, Categorie> categorie, final Function<String, Consigne.Icone> icone)
    {
        final Parcours.Etat etat = ctx.etat();
        final Parcours.Objectif suivi = suiviEffectif(ctx.suivi(), etat);
        if (suivi == null)
        {
            return null;
        }
        if (ctx.fait(CHEVAL, null) != null)
        {
            return chevalConsigne(ctx, icone);
        }
        if (suivi.id().equals(Parcours.FIN))
        {
            final List<Consigne.Pas> idees = new ArrayList<>();
            FIN.forEach(each -> idees.add(new Consigne.Pas(each, Consigne.Etat.IDEE)));
            if ("non".equals(ctx.fait("classe", null)))
            {
                idees.add(new Consigne.Pas(CLASSE, Consigne.Etat.IDEE));
            }
            return new Consigne(ET_MAINTENANT, null, null, null, null, idees, null, null, FIN_NOTE, GRANDIR, 0, 0, false, false);
        }
        final Chapitre ch = chapitre(suivi, ctx);
        if (!ctx.ville())
        {
            return sansVille(ctx, icone, ch);
        }
        final Parcours.Tache t = enCours(suivi, etat);
        if (t == null)
        {
            return null;
        }
        final String cible = ctx.fait("cible", null);
        final Consigne.Cible vers = cible == null ? null : new Consigne.Cible(Monde.titre(cible), ctx.nombre("distanceCible"));
        final String loin = cible == null ? null : "À " + ctx.nombre("distanceCible") + " blocs : suis la flèche, ou ouvre-" + Monde.pronom(cible) + " depuis la baguette.";
        final List<Consigne.Pas> pas = pas(suivi, t, etat);
        if (chantier(t, etat))
        {
            // Nothing to do but wait: pale, no verb; the step counter only where a single site can be meant
            final boolean unSeul = suivi.taches().stream().filter(x -> x.type() == Parcours.Tache.Type.BATIR).count() == 1;
            return new Consigne(Monde.titre(t.cle()) + " en chantier…", suivi.id().equals(Parcours.FONDER) ? ATTENTE : null, null, icone.apply(t.cle()), null,
              unSeul ? pas : List.of(), null, null, null, ch.nom(), ch.faites(), ch.total(), true, ch.pret());
        }
        String texte = t.texte();
        String raison = suivi.raison();
        String relance = null;
        Consigne.Ou ou = null;
        Consigne.Compteur compteur = null;
        Consigne.Icone image = null;
        switch (t.type())
        {
            case OUVRIR ->
            {
                image = icone.apply(t.cle());
                if (t.cle().equals("townhall"))
                {
                    texte = "Ouvre ton hôtel de ville";
                    relance = "Clic droit sur un de ses murs.";
                }
                else if (t.cle().equals("warehouse"))
                {
                    texte = "Ouvre ton entrepôt";
                    raison = "Un cadeau t'attend.";
                    relance = loin;
                }
                else
                {
                    relance = loin;
                }
            }
            case ACTION ->
            {
                final Categorie c = CATEGORIE_ACTION.get(t.cle());
                image = c == null ? null : new Consigne.Icone(null, c.id());
                ou = c == null ? null : new Consigne.Ou("Catalogue › " + c.nom(), c.id());
                switch (t.cle())
                {
                    case Parcours.INVITATION ->
                    {
                        texte = "Invite ton binôme";
                        image = icone.apply("townhall");
                        // Kept beside the arrow: the arrow leads to the building, not to its page
                        ou = new Consigne.Ou(MEMBRES, null);
                        relance = "Seul ? Dis-le sur la page Membres.";
                    }
                    case Parcours.CHEMIN ->
                    {
                        texte = "Trace un chemin";
                        relance = "Deux clics au sol suffisent.";
                    }
                    case "terrassement" ->
                    {
                        texte = "Aplanis une zone";
                        raison = "Sous tes bâtiments, le sol s'aplanit seul. Ici, à la main.";
                        image = new Consigne.Icone(null, "GROUNDS");
                        ou = new Consigne.Ou("Catalogue › Aménagements", "GROUNDS");
                        relance = "Catalogue › Aménagements, carte « Terraformation ».";
                    }
                    case Parcours.FILONS ->
                    {
                        texte = "Ramasse l'or de la mine";
                        image = icone.apply("mine_couronnes");
                        relance = loin;
                    }
                    case Parcours.SOIN ->
                    {
                        texte = "Règle une doléance";
                        raison = "Un habitant est malade : paie son soin à l'Intendance.";
                        image = icone.apply("townhall");
                        ou = new Consigne.Ou(INTENDANCE, null);
                        relance = "Ouvre l'hôtel de ville, page Intendance.";
                    }
                    case Parcours.RECRUTEMENT ->
                    {
                        texte = "Recrute un légionnaire";
                        raison = null;
                        image = icone.apply("combatacademy");
                        relance = loin;
                    }
                    case Parcours.MURAILLE ->
                    {
                        texte = "Trace une muraille";
                        raison = "Offerte, quelle que soit sa taille : entoure toute ta ville.";
                        relance = "Trace-la autour de tes bâtiments.";
                    }
                    case Parcours.RECOLTE ->
                    {
                        texte = "Récolte les caisses";
                        raison = "Les autres s'échangent avec tes alliés.";
                        image = icone.apply("depot_regional");
                        relance = loin;
                    }
                    case Parcours.DECORE ->
                    {
                        texte = "Construis une décoration";
                        relance = "N'importe laquelle fait l'affaire.";
                    }
                    default ->
                    {
                    }
                }
            }
            case BATIR ->
            {
                image = icone.apply(t.cle());
                if (t.nombre() == 1 && t.niveau() > 1)
                {
                    // The town hall's level 2
                    final boolean tout = ctx.oui("peutAmeliorer");
                    if (ctx.oui("chantierNiveau2"))
                    {
                        return new Consigne("Niveau 2 en chantier…", null, null, image, null, List.of(), null, null, null, ch.nom(), ch.faites(), ch.total(), true, false);
                    }
                    return new Consigne("Améliore l'hôtel de ville", tout ? "Tu as tout ! Débloque l'armée, le commerce, les murailles." : suivi.raison(),
                      "Ouvre-le, puis clique « Améliorer ».", image, null, List.of(), vers, new Consigne.Ou(AMELIORER, null), null, ch.nom(), ch.faites(),
                      ch.total(), false, false);
                }
                final Categorie c = categorie.apply(t.cle());
                final String rayon = c == null ? null : c.nom();
                String nomExact = null;
                relance = suivi.facultatif() ? null : BAGUETTE;
                switch (t.cle())
                {
                    case "warehouse" -> texte = "Construis un entrepôt";
                    case "residence" ->
                    {
                        texte = "Construis " + t.nombre() + " habitations";
                        final int n = Parcours.avancement(t, etat);
                        compteur = new Consigne.Compteur(n, t.nombre());
                        // The reason leaves at the task's first progress (8.5)
                        raison = n > 0 ? null : raison;
                        relance = "Pose-les où tu veux, l'une après l'autre.";
                    }
                    case "banque_regionale" ->
                    {
                        texte = "Construis la banque";
                        final boolean mine = etat.poses("mine_couronnes") > 0;
                        raison = mine ? "Sans elle, impossible de ramasser l'or de la mine." : "Elle garde l'or de ta ville.";
                        relance = mine ? null : BAGUETTE;
                        nomExact = "Banque régionale";
                    }
                    case "mine_couronnes" ->
                    {
                        texte = "Construis la mine";
                        raison = "Elle produit de l'or.";
                        nomExact = "Mine à couronnes";
                    }
                    case "chickenherder" -> texte = "Construis le poulailler";
                    case "cook" ->
                    {
                        texte = "Construis le restaurant";
                        raison = "Il cuisine la viande du poulailler.";
                    }
                    case "barracks" -> texte = "Construis la caserne";
                    case "combatacademy" ->
                    {
                        texte = "Construis l'académie";
                        raison = "Tu y recrutes tes soldats.";
                        nomExact = "Académie de combat";
                    }
                    case "depot_regional" ->
                    {
                        texte = "Construis le dépôt";
                        raison = "Il fabrique les caisses de ta région.";
                        nomExact = "Dépôt Régional";
                    }
                    case "farmer" -> texte = "Construis une ferme";
                    case "lumberjack" -> texte = "Construis un bûcheron";
                    case "guardtower" ->
                    {
                        texte = "Construis une tour";
                        nomExact = "Tour de garde";
                    }
                    case "tavern" -> texte = "Construis une taverne";
                    case "relais_commercial" ->
                    {
                        texte = "Construis un relais";
                        nomExact = "Relais commercial";
                    }
                    default ->
                    {
                    }
                }
                ou = rayon == null ? null : new Consigne.Ou(nomExact == null ? "Catalogue › " + rayon : rayon + " › " + nomExact, c.id());
            }
        }
        return new Consigne(texte, raison, relance, image, compteur, pas, vers, ou, null, ch.nom(), ch.faites(), ch.total(), false, ch.pret());
    }

    /** The objective's tasks as steps, the one in progress marked: « 2/3 » on the card. */
    private static List<Consigne.Pas> pas(final Parcours.Objectif o, final Parcours.Tache enCours, final Parcours.Etat etat)
    {
        if (o.taches().size() < 2)
        {
            return List.of();
        }
        final List<Consigne.Pas> pas = new ArrayList<>();
        boolean avant = true;
        for (final Parcours.Tache each : o.taches())
        {
            final boolean ici = each.equals(enCours);
            pas.add(new Consigne.Pas(each.texte(), ici ? Consigne.Etat.EN_COURS : avant || Parcours.tacheFaite(each, etat) ? Consigne.Etat.FAIT : Consigne.Etat.A_VENIR));
            avant &= !ici;
        }
        return pas;
    }

    /** The chapter's short name and its dots: the objectives of the followed one's act, the end card left out. */
    private static Chapitre chapitre(final Parcours.Objectif suivi, final Contexte ctx)
    {
        if (suivi.facultatif())
        {
            return new Chapitre(DECOUVRIR, 0, 0, false);
        }
        int faites = 0;
        int total = 0;
        for (final Parcours.Objectif o : Parcours.objectifs())
        {
            if (o.acte() != suivi.acte() || o.facultatif() || o.id().equals(Parcours.FIN))
            {
                continue;
            }
            total++;
            faites += Parcours.fait(o, ctx.etat()) || ctx.etat().payes().contains(o.id()) ? 1 : 0;
        }
        final Parcours.Objectif niveau2 = Parcours.byId(Parcours.NIVEAU2);
        final boolean pret = suivi.acte() == Parcours.Acte.NIVEAU_2 && !suivi.id().equals(Parcours.NIVEAU2) && ctx.oui("peutAmeliorer") && niveau2 != null
                               && Parcours.ouvert(niveau2, ctx.etat());
        return new Chapitre(switch (suivi.acte())
        {
            case FONDER -> CHAPITRE1;
            case NIVEAU_2 -> CHAPITRE2;
            case DEFENDRE -> GRANDIR;
            default -> DECOUVRIR;
        }, faites, total, pret);
    }

    private static Consigne chevalConsigne(final Contexte ctx, final Function<String, Consigne.Icone> icone)
    {
        final int etape = Math.max(1, Math.min(3, ctx.nombre(CHEVAL)));
        final String[] textes = {"Parle au marchand", "Choisis ton cheval", "Monte en selle"};
        final String[] raisons = {CHEVAL_RAISON, "Choisis sa robe et son nom.", "Siffle-le : touche " + ctx.fait("sifflet", "P") + "."};
        final String[] relances = {"Il t'attend aux écuries.", "Reparle au marchand de chevaux.", "Clic droit sur ton cheval."};
        final Consigne.Cible vers = etape < 3 ? new Consigne.Cible("Marchand de chevaux", ctx.nombre("distanceCible")) : null;
        return new Consigne(textes[etape - 1], raisons[etape - 1], relances[etape - 1], icone.apply("selle"), new Consigne.Compteur(etape, 3), List.of(), vers, null,
          null, CHAPITRE1, 0, 2, false, false);
    }

    private static Consigne sansVille(final Contexte ctx, final Function<String, Consigne.Icone> icone, final Chapitre ch)
    {
        final Consigne.Icone baguette = icone.apply("baguette");
        if (ctx.oui("horsEmpire"))
        {
            return new Consigne("Reviens dans l'Empire", "Tu ne peux pas fonder de ville ici.", null, baguette, null, List.of(), null, null, null, ch.nom(),
              ch.faites(), ch.total(), false, false);
        }
        if (ctx.fait(SORTIE, null) != null)
        {
            final int reste = ctx.nombre(SORTIE);
            final boolean murs = ctx.oui("dansLesMurs");
            return new Consigne(murs ? "Sors de la cité" : "Éloigne-toi de la cité", SORTIE_RAISON,
              murs ? "Sors par le pont-levis, au sud." : "Continue tout droit : encore " + reste + (reste > 1 ? " blocs." : " bloc."), baguette,
              murs ? null : new Consigne.Compteur(reste, 0, reste > 1 ? "blocs" : "bloc"), List.of(), null, null, AMI, ch.nom(), ch.faites(), ch.total(), false, false);
        }
        if ("nom".equals(ctx.fait("vise", null)))
        {
            return new Consigne("Nomme ta ville", null, "Clic droit sur le bloc posé.", icone.apply("townhall"), null, List.of(), null, null, null, ch.nom(),
              ch.faites(), ch.total(), false, false);
        }
        return new Consigne("Trouve où fonder ta ville", "Puis ouvre la baguette de ton inventaire.", "L'endroit te plaît ? Baguette en main, clic droit.", baguette,
          null, List.of(), null, null, AMI, ch.nom(), ch.faites(), ch.total(), false, false);
    }

    /**
     * The task an objective was paid for, as the card wrote it last: the success line of the change of task.
     */
    public static String reussite(final Parcours.Objectif o)
    {
        return switch (o.id())
        {
            case Parcours.STOCK -> "Ouvre ton entrepôt";
            case Parcours.DIRIGER -> "Ouvre ton hôtel de ville";
            case Parcours.BINOME -> "Invite ton binôme";
            case Parcours.LOGER -> "Construis " + Parcours.HABITATIONS + " habitations";
            case Parcours.OR -> "Ramasse l'or de la mine";
            case Parcours.NOURRIR -> "Construis le restaurant";
            case Parcours.NIVEAU2 -> "Améliore l'hôtel de ville";
            case Parcours.GARNISON -> "Recrute un légionnaire";
            case Parcours.CAISSES -> "Récolte les caisses";
            case Parcours.DECORATION -> "Construis une décoration";
            case Parcours.TOUR -> "Construis une tour";
            case Parcours.RELAIS -> "Construis un relais";
            default -> o.facultatif() || o.taches().size() != 1 ? o.titre() : o.taches().get(0).texte();
        };
    }
}
