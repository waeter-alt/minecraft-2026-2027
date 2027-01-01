package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.consigne.Consigne;
import fr.kodistan.interregne.network.RivaleSyncPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * What the HUD's quest card says for a state (tuto-interface, table {@code consignes.md}): one task, pure, tested by JUnit
 * ({@code CartesConsigneTest}). Before the town the horse, the way out of the city and the wand; then one line a state of
 * the followed objective, « … en chantier… » while its site rises; the end card « Et maintenant ? » and its leads.
 * Facts read from {@link Contexte#faits}: see {@link #consigne}.
 */
public final class Cartes
{
    public static final String AMI = "Un ami a déjà une ville ? Demande-lui de t'y ajouter.";
    /** Fact: the blocks the founder still has to walk away from the imperial city (colony.FondationLimites). */
    public static final String SORTIE = "sortieCite";
    /** Fact: « oui » when the arrow leads to a clear, free ground to found on ({@code TerrainLibre}). */
    public static final String TERRAIN = "terrain";
    /**
     * Fact: where the wand is, {@link #EN_MAIN} or {@link #DANS_LA_BARRE}, once the player may found where he stands
     * ({@code ClientTutorial.faitsFondation}); absent before that, and when the wand is elsewhere: the card then says so.
     */
    public static final String SCEPTRE = "sceptre";
    public static final String EN_MAIN = "main";
    public static final String DANS_LA_BARRE = "barre";
    /** The card once he may found here, the wand within reach (mock-up {@code barre.html}). */
    public static final String FONDER_ICI = "Fonde ta ville";
    public static final String PRENDS_LE_SCEPTRE = "Prends ton sceptre.";
    public static final String OUVRE_LE_CATALOGUE = "Clic droit : le catalogue";
    /** Blocks still to walk away from another town before founding is allowed (absent when it is). */
    public static final String VOISINE = "villeVoisine";
    /** How long he still waits after leaving his town, written out; absent when he may found. */
    public static final String ATTENTE = "attenteFondation";
    /** The player is down in a ravine or a cave, the arrow's goal far above. */
    public static final String ENFONCE = "enfonce";
    static final String REMONTER = "Remonte d'abord : creuse un escalier.";
    /**
     * Fact: the step of the free horse (ecurie.PremierCheval: 1 talk to the dealer, 2 choose, 3 ride), while still in the city.
     * With it, {@code marchand} (« oui » when the crosshair is on him) and {@code sifflet} (the key that calls the horse).
     */
    public static final String CHEVAL = "cheval";
    public static final String CHEVAL_RAISON = "Il te portera loin de la cité.";
    public static final String SORTIE_RAISON = "On ne fonde pas de ville près de la cité impériale.";
    public static final String GRANDIR = "Fais grandir ta ville";
    /** Where the binôme is invited (mock-up {@code carteTuto}). */
    public static final String MEMBRES = "Hôtel de ville › Membres";
    /** Fact: « oui » once the town's warehouse holds no crate to sell ({@code ManqueCaisses}). */
    public static final String SANS_CAISSE = "sansCaisse";
    /** Where the grievances are settled. */
    public static final String INTENDANCE = "Hôtel de ville › Intendance";
    /** The fact naming the G key while it opens the Intendance: absent (a war, a proposal, no key), the town hall is said. */
    public static final String TOUCHE_INTENDANCE = "toucheIntendance";
    /** The key of the kingdom map, absent when the player left it none. */
    public static final String TOUCHE_CARTE = "toucheCarte";
    /** The end card's line while the player has no class yet (fact {@code classe} « non »): the K key, nothing opens by itself. */
    public static final String CLASSE = "Choisis ta classe";
    /** Facts: the skill tree's key and the diplomacy's, as the player's keyboard writes them; absent when they have none. */
    public static final String TOUCHE_ARBRE = "toucheArbre";
    public static final String TOUCHE_DIPLOMATIE = "toucheDiplomatie";
    /** The actions done from a catalogue category, and that category (label, {@code CatalogueIndex.Need} name). */
    public static final java.util.Map<String, Categorie> CATEGORIE_ACTION = java.util.Map.of(
      Parcours.CHEMIN, new Categorie("Aménagements", "GROUNDS"),
      Parcours.TERRASSEMENT, new Categorie("Aménagements", "GROUNDS"),
      Parcours.MURAILLE, new Categorie("Murailles", "WALLS"),
      Parcours.DECORE, new Categorie("Décoration", "DECORATION"));
    // Short, he read it in passing (naif-4); from this card on the build mode draws the neighbours' maximum level again
    // (ClientTutorial.guide), without a line to say it: nobody found them by it
    public static final List<String> FIN = List.of(
      "Vise le niveau 3 : la cuisine.",
      "Cité impériale : boutiques, arène.");
    /** In place of the first, once the town hall is at that level. */
    public static final String CUISINE = "Construis une cuisine.";
    /** One more idea, until the trade with the Empire has been tried. */
    public static final String COMMERCE = "Relais : vends à l'Empire.";
    /** One more idea, when there is a town to ally with (fact {@link #AUTRE_VILLE}); the tutorial's rival is none. */
    public static final String ALLIES = "Trouve des alliés";
    public static final String AUTRE_VILLE = "autreVille";
    public static final String FIN_NOTE = "D'autres idées : hôtel de ville › Tutoriel.";
    // --- The war act (tuto n°2): the rival town, as the server says it (network.RivaleSyncPayload) ---
    /** The world arrow's target type for the rival's town hall (not a building of the player's town). */
    public static final String RIVALE = "rivale";
    /** Fact: the rival's name. */
    public static final String RIVALE_NOM = "rivaleNom";
    /** Fact: its phase, a {@code RivaleSyncPayload} constant. */
    public static final String RIVALE_PHASE = "rivalePhase";
    /** The rival's messenger, as a target of the arrow. */
    public static final String MESSAGER = "messager";
    /** Fact: « oui » when the town is at war with it and has no troops out (an assault lost): « Lance l'assaut » again. */
    public static final String RELANCER = "relancer";
    /** The troops wait before the rival for the player: the assault starts when he gets there. */
    public static final String ATTENDU = "attendu";
    public static final String DIPLOMATIE = "Hôtel de ville › Diplomatie";
    public static final String RECONSTRUIRE = "Hôtel de ville › Tout reconstruire";
    public static final String CHAPITRE_GUERRE = "La guerre";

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
     * The task the card writes and the arrows follow for this one. A step of the Relais may miss what it is done with: the
     * Relais itself (demolished), the warehouse, a crate to sell. The course's own task that brings it stands for it; the
     * objective followed stays the same, so the step comes back by itself.
     */
    @Nullable
    public static Parcours.Tache tacheAffichee(@Nullable final Parcours.Tache tache, final Parcours.Etat etat, final boolean sansCaisse)
    {
        if (tache != null && tache.cle().equals(Parcours.PLAT))
        {
            return etat.niveau("kitchen") < 1 ? Parcours.byId(Parcours.CUISINE).taches().get(0) : tache;
        }
        if (tache == null || tache.type() != Parcours.Tache.Type.ACTION || Parcours.ou(tache.cle().equals(Parcours.ROUTE) ? Parcours.ROUTE_IMPERIALE : tache.cle()) == null)
        {
            return tache;
        }
        if (etat.niveau("relais_commercial") < 1)
        {
            return Parcours.byId(Parcours.RELAIS).taches().get(0);
        }
        if (!tache.cle().equals(Parcours.ROUTE) && etat.niveau("warehouse") < 1)
        {
            return Parcours.byId(Parcours.STOCK).taches().get(0);
        }
        return tache.cle().equals(Parcours.VENTE_CAISSE) && sansCaisse ? Parcours.byId(Parcours.CAISSES).taches().get(etat.niveau("depot_regional") < 1 ? 0 : 1) : tache;
    }

    /**
     * A placement task whose buildings are all placed and not all built yet: its site rises.
     */
    static boolean chantier(final Parcours.Tache t, final Parcours.Etat etat)
    {
        return t.type() == Parcours.Tache.Type.BATIR && t.niveau() == 1 && !Parcours.tacheFaite(t, etat) && etat.poses(t.cle()) >= t.nombre();
    }

    // --- The task of the moment (tuto-interface: one line a state, table consignes.md) ---

    public static final String CHAPITRE1 = "Fonde ta ville";
    public static final String CHAPITRE2 = "Vers le niveau 2";
    public static final String DECOUVRIR = "Facultatif";
    /** The end card's title: the words of the server's last banner, so that nobody wonders whether it is over (naif-2). */
    public static final String ET_MAINTENANT = "Tutoriel terminé";
    public static final String AMELIORER = "Hôtel de ville › Améliorer";
    private static final String BAGUETTE = "Utilise le sceptre : clic droit.";

    private record Chapitre(String nom, int faites, int total, boolean pret)
    {
    }

    /**
     * The objective the card writes: the one followed, except that the town hall's upgrade only becomes the task once the
     * binôme, the terraforming, the paths and the gold are done (decision 9.6, {@code Parcours.AVANT_NIVEAU2}). Parcours.suivi
     * already says so when the town can pay; this holds the same line whoever built the context.
     */
    @Nullable
    public static Parcours.Objectif suiviEffectif(@Nullable final Parcours.Objectif suivi, final Parcours.Etat etat)
    {
        if (suivi == null || !suivi.id().equals(Parcours.NIVEAU2))
        {
            return suivi;
        }
        boolean reste = false;
        for (final String id : Parcours.AVANT_NIVEAU2)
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
     * yet), {@code sceptre}, {@code peutAmeliorer}, {@code chantierNiveau2}, {@code cible}, {@code distanceCible}, {@code classe}.
     *
     * @param categorie the catalogue category of a building type, or null when unknown
     * @param icone     the icon of a building type, of « baguette » or of « selle », or null
     */
    @Nullable
    public static Consigne consigne(final Contexte ctx, final Function<String, Categorie> categorie, final Function<String, Consigne.Icone> icone)
    {
        final Consigne c = laTache(ctx, categorie, icone);
        // The arrow goes through the rock: first the way up
        return c == null || c.attente() || !ctx.oui(ENFONCE) ? c
          : new Consigne(c.texte(), REMONTER, null, c.icone(), c.compteur(), c.pas(), c.cible(), c.ou(), c.note(), c.chapitre(), c.faites(), c.total(), false, c.pret());
    }

    @Nullable
    private static Consigne laTache(final Contexte ctx, final Function<String, Categorie> categorie, final Function<String, Consigne.Icone> icone)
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
            if (etat.niveau("townhall") >= Parcours.NIVEAU_CUISINE)
            {
                // The level is there: the kitchen itself, or nothing once it cooks
                idees.remove(0);
                if (!Parcours.fait(Parcours.byId(Parcours.CUISINE), etat))
                {
                    idees.add(0, new Consigne.Pas(CUISINE, Consigne.Etat.IDEE));
                }
            }
            if (ctx.oui(AUTRE_VILLE))
            {
                idees.add(idees.size() - 1, new Consigne.Pas(avecTouche(ALLIES, ctx.fait(TOUCHE_DIPLOMATIE, null)), Consigne.Etat.IDEE));
            }
            if (!Parcours.fait(Parcours.byId(Parcours.VENTE_OBJET), etat) && !etat.actions().contains(Parcours.ROUTE_IMPOSSIBLE))
            {
                idees.add(0, new Consigne.Pas(COMMERCE, Consigne.Etat.IDEE));
            }
            if ("non".equals(ctx.fait("classe", null)))
            {
                idees.add(new Consigne.Pas(avecTouche(CLASSE, ctx.fait(TOUCHE_ARBRE, null)), Consigne.Etat.IDEE));
            }
            return new Consigne(ET_MAINTENANT, null, null, null, null, idees, null, null, FIN_NOTE, "", 0, 0, false, false);
        }
        final Chapitre ch = chapitre(suivi, ctx);
        if (!ctx.ville())
        {
            return sansVille(ctx, icone, ch);
        }
        final Parcours.Tache suivie = enCours(suivi, etat);
        final Parcours.Tache t = tacheAffichee(suivie, etat, ctx.oui(SANS_CAISSE));
        if (t == null)
        {
            return null;
        }
        final boolean remplacee = !t.equals(suivie);
        final String cible = ctx.fait("cible", null);
        final Consigne.Cible vers = cible == null ? null
          : new Consigne.Cible(RIVALE.equals(cible) ? ctx.fait(RIVALE_NOM, "Ville rivale") : Monde.titre(cible), ctx.nombre("distanceCible"));
        // Out of the town the wand stays closed: only the arrow, which leads back
        final boolean dehors = ctx.oui("horsDeSaVille");
        final String baguette = dehors ? "Suis la flèche." : BAGUETTE;
        final String loin = cible == null ? null : dehors ? "Suis la flèche."
          : "Suis la flèche, ou ouvre-" + Monde.pronom(cible) + " avec le sceptre.";
        final List<Consigne.Pas> pas = pas(suivi, t, etat);
        // Its own objective was paid long ago: the site is read on the town
        if (chantier(t, etat) || remplacee && t.type() == Parcours.Tache.Type.BATIR && etat.poses(t.cle()) > 0)
        {
            // Nothing to do but wait: pale, no verb; the step counter only where a single site can be meant
            final boolean unSeul = suivi.taches().stream().filter(x -> x.type() == Parcours.Tache.Type.BATIR).count() == 1;
            return new Consigne(Monde.titre(t.cle()) + " en chantier…", null, null, icone.apply(t.cle()), null,
              unSeul ? pas : List.of(), null, null, null, ch.nom(), ch.faites(), ch.total(), true, ch.pret());
        }
        String texte = t.texte();
        // A reason cut on the server is empty: no pale line for it
        String raison = remplacee || suivi.raison().isEmpty() ? null : suivi.raison();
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
                    relance = "Sceptre en main, clic droit sur un mur.";
                }
                else if (t.cle().equals(Parcours.CARTE))
                {
                    final String touche = ctx.fait(TOUCHE_CARTE, null);
                    ou = new Consigne.Ou(touche == null ? "Hôtel de ville › Carte" : "[" + touche + "] ou à l'hôtel de ville", null);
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
                    case Parcours.TERRASSEMENT ->
                    {
                        texte = "Aplanis une zone";
                        // The card's name in the catalogue is another word: said at once, not in the nudge only
                        raison = "Carte « Terraformation ».";
                        image = new Consigne.Icone(null, "GROUNDS");
                        ou = new Consigne.Ou("Catalogue › Aménagements", "GROUNDS");
                        relance = null;
                    }
                    case Parcours.FILONS ->
                    {
                        texte = "Ramasse les couronnes";
                        image = icone.apply("mine_couronnes");
                        relance = loin;
                    }
                    case Parcours.SOIN ->
                    {
                        texte = "Règle une doléance";
                        raison = "Un habitant est malade.";
                        image = icone.apply("townhall");
                        final String touche = ctx.fait(TOUCHE_INTENDANCE, null);
                        ou = new Consigne.Ou(touche == null ? INTENDANCE : "Appuie sur " + touche, null);
                    }
                    case Parcours.RECRUTEMENT ->
                    {
                        texte = "Recrute " + Parcours.RECRUES + " soldats";
                        final int recrues = Parcours.recrues(etat.actions());
                        compteur = new Consigne.Compteur(recrues, Parcours.RECRUES);
                        raison = recrues > 0 ? null : "Les deux derniers sont offerts.";
                        image = icone.apply("combatacademy");
                        relance = loin;
                    }
                    case Parcours.MURAILLE ->
                    {
                        texte = "Trace une muraille";
                        raison = "Offerte, quelle que soit sa taille : entoure toute ta ville.";
                    }
                    case Parcours.RECOLTE ->
                    {
                        texte = "Récolte les caisses";
                        raison = null;
                        image = icone.apply("depot_regional");
                        relance = loin;
                    }
                    case Parcours.ROUTE ->
                    {
                        raison = "Tes caravanes y vendront et achèteront des caisses.";
                        image = icone.apply("relais_commercial");
                        ou = new Consigne.Ou(Parcours.ou(suivi.id()), null);
                        relance = loin;
                    }
                    case Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET ->
                    {
                        image = icone.apply("relais_commercial");
                        ou = new Consigne.Ou(Parcours.ou(suivi.id()), null);
                        relance = loin;
                    }
                    case Parcours.PLAT ->
                    {
                        raison = "Il rejoint le menu du restaurant.";
                        image = icone.apply("kitchen");
                        ou = new Consigne.Ou("Cuisine › Recettes", null);
                        relance = loin;
                    }
                    case Parcours.DECORE ->
                    {
                        texte = "Construis une décoration";
                    }
                    case Parcours.REPOUSSE, Parcours.GUERRE, Parcours.ASSAUT, Parcours.CONQUETE ->
                    {
                        return guerre(ctx, t, vers, icone, pas, ch);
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
                    // The town hall's level 2, or the habitation's right after it
                    final boolean tout = ctx.oui("peutAmeliorer");
                    if (ctx.oui("chantierNiveau2"))
                    {
                        return new Consigne("Niveau 2 en chantier…", null, null, image, null, List.of(), null, null, null, ch.nom(), ch.faites(), ch.total(), true, false);
                    }
                    if (Parcours.ameliorer(t))
                    {
                        return new Consigne(texte, dehors ? "Suis la flèche." : raison, dehors ? null : loin, image, null, List.of(), vers, null, null, ch.nom(), ch.faites(),
                          ch.total(), false, false);
                    }
                    return new Consigne("Améliore l'hôtel de ville", tout ? "Tu as tout ! Débloque l'armée, le commerce, les murailles." : raison,
                      null, image, null, List.of(), vers, new Consigne.Ou(AMELIORER, null), null, ch.nom(), ch.faites(),
                      ch.total(), false, false);
                }
                final Categorie c = categorie.apply(t.cle());
                final String rayon = c == null ? null : c.nom();
                relance = suivi.facultatif() ? null : baguette;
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
                        raison = mine ? "Sans elle, impossible de ramasser les couronnes." : raison;
                        relance = mine ? null : baguette;
                    }
                    case "mine_couronnes" ->
                    {
                        texte = "Construis la mine";
                        raison = null;
                    }
                    case "chickenherder" -> texte = "Construis le poulailler";
                    case "cook" ->
                    {
                        texte = "Construis le restaurant";
                        raison = null;
                    }
                    case "barracks" -> texte = "Construis la caserne";
                    case "combatacademy" ->
                    {
                        texte = "Construis l'académie";
                        raison = null;
                    }
                    case "depot_regional" ->
                    {
                        texte = "Construis le dépôt";
                        raison = null;
                    }
                    case "farmer" -> texte = "Construis une ferme";
                    case "lumberjack" -> texte = "Construis un bûcheron";
                    case "guardtower" ->
                    {
                        texte = "Construis une tour";
                    }
                    case "tavern" -> texte = "Construis une taverne";
                    case "kitchen" -> texte = "Construis une cuisine";
                    case "relais_commercial" ->
                    {
                        texte = "Construis un relais";
                    }
                    default ->
                    {
                    }
                }
                // The category alone: the task already names the building, and its exact name cost the card a sixth line
                ou = rayon == null ? null : new Consigne.Ou("Catalogue › " + rayon, c.id());
            }
        }
        if (dehors && vers != null && !Parcours.INVITATION.equals(t.cle()) && !Parcours.SOIN.equals(t.cle()))
        {
            // At once, and without the way through a catalogue that does not open here
            raison = "Suis la flèche.";
            relance = null;
            ou = null;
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
            // Level 2 bought early, what is left of the act no longer leads there
            case NIVEAU_2 -> niveau2 != null && Parcours.fait(niveau2, ctx.etat()) ? GRANDIR : CHAPITRE2;
            case DEFENDRE -> GRANDIR;
            case GUERRE -> CHAPITRE_GUERRE;
            default -> DECOUVRIR;
        }, faites, total, pret);
    }

    /**
     * The war act's tasks. The rival's phase picks the line of « Repousse l'assaut »: coming, under way (no arrow: the
     * fight is at home), lost (rebuild first, it comes back after). Its troops gone without its town hall taken: launch again.
     */
    private static Consigne guerre(final Contexte ctx, final Parcours.Tache t, @Nullable final Consigne.Cible vers, final Function<String, Consigne.Icone> icone,
      final List<Consigne.Pas> pas, final Chapitre ch)
    {
        final String nom = ctx.fait(RIVALE_NOM, "");
        final Consigne.Icone epee = icone.apply("epee");
        final Consigne.Ou diplomatie = new Consigne.Ou(DIPLOMATIE, null);
        switch (t.cle())
        {
            case Parcours.REPOUSSE ->
            {
                final Consigne.Icone bouclier = icone.apply("bouclier");
                return switch (ctx.nombre(RIVALE_PHASE))
                {
                    case RivaleSyncPayload.ASSAUT -> new Consigne("Repousse l'assaut", "Abats ses soldats, ou tiens jusqu'au bout.", null, bouclier, null, List.of(), null, null,
                      null, ch.nom(), ch.faites(), ch.total(), false, ch.pret());
                    case RivaleSyncPayload.RECONSTRUIRE -> new Consigne("Ta ville se relève…", "Sans frais.", null, icone.apply("townhall"), null, List.of(), null, null, null,
                      ch.nom(), ch.faites(), ch.total(), true, ch.pret());
                    case RivaleSyncPayload.EN_ROUTE -> new Consigne("Une ville rivale approche…", null, null, bouclier, null, List.of(), null, null, null,
                      ch.nom(), ch.faites(), ch.total(), true, ch.pret());
                    case RivaleSyncPayload.APPROCHE -> new Consigne("Parle au messager", nom.isEmpty() ? "Une ville rivale l'envoie." : nom + " l'envoie.", null, bouclier, null, List.of(), vers,
                      null, null, ch.nom(), ch.faites(), ch.total(), false, ch.pret());
                    // His legionnaire of the act before may be dead by now, and nothing else told him
                    case RivaleSyncPayload.SANS_SOLDAT -> new Consigne("Recrute un légionnaire", (nom.isEmpty() ? "Une ville rivale" : nom) + " va attaquer, et tu n'as aucun soldat.", null,
                      icone.apply("combatacademy"), null, List.of(), vers, null, null, ch.nom(), ch.faites(), ch.total(), false, ch.pret());
                    // Posed only once a member stands in his town
                    default -> new Consigne("Repousse l'assaut", "Une ville rivale va attaquer la tienne.", "Rentre dans ta ville.", bouclier, null, List.of(), vers,
                      null, null, ch.nom(), ch.faites(), ch.total(), false, ch.pret());
                };
            }
            case Parcours.GUERRE ->
            {
                // The name in the reason: « Déclare la guerre à Sombreval » passed the card's 25 characters
                return new Consigne("Déclare la guerre", nom.isEmpty() ? null : "Venge-toi de " + nom + ".", null, epee, null, pas, vers, diplomatie, null,
                  ch.nom(), ch.faites(), ch.total(), false, ch.pret());
            }
            case Parcours.ASSAUT ->
            {
                // Said here: a town without soldiers would go and recruit first
                return new Consigne("Lance l'assaut", "Des renforts se joignent à toi.", null, epee, null, pas, vers, diplomatie, null, ch.nom(), ch.faites(),
                  ch.total(), false, ch.pret());
            }
            default ->
            {
                if (ctx.oui(RELANCER))
                {
                    return new Consigne("Relance l'assaut", "Des renforts se joignent à toi.", null, epee, null, pas, vers, diplomatie, null, ch.nom(), ch.faites(),
                      ch.total(), false, ch.pret());
                }
                return new Consigne("Prends son hôtel de ville", ctx.oui(ATTENDU) ? "Tes troupes t'attendent devant" + (nom.isEmpty() ? "" : " " + nom) + "." : "Tes troupes l'attaquent en dernier.", null, epee, null, pas, vers, null, null, ch.nom(),
                  ch.faites(), ch.total(), false, ch.pret());
            }
        }
    }

    /**
     * The building type the world arrow points at for a war act's action, or null for none: the town hall (the hub, its
     * Diplomatie page and « Tout reconstruire » are there), {@link #RIVALE} to take its town hall, nothing during its assault.
     */
    @Nullable
    public static String cibleGuerre(final String action, final int phase, final boolean relancer)
    {
        return switch (action)
        {
            // Nothing to open while its troops come or fight
            case Parcours.REPOUSSE -> switch (phase)
            {
                case RivaleSyncPayload.APPROCHE -> MESSAGER;
                case RivaleSyncPayload.SANS_SOLDAT -> "combatacademy";
                // No rival yet: he is away from his town
                case RivaleSyncPayload.AUCUNE -> "townhall";
                default -> null;
            };
            case Parcours.GUERRE, Parcours.ASSAUT -> "townhall";
            case Parcours.CONQUETE -> relancer ? "townhall" : RIVALE;
            default -> null;
        };
    }

    /** « Siffle-le : touche P. », or « Siffle-le. » for a player who left the action without a key. */
    public static String avecTouche(final String texte, final String touche)
    {
        return texte + (touche == null || touche.isEmpty() ? "." : " : touche " + touche + ".");
    }

    private static Consigne chevalConsigne(final Contexte ctx, final Function<String, Consigne.Icone> icone)
    {
        final int etape = Math.max(1, Math.min(3, ctx.nombre(CHEVAL)));
        final String[] textes = {"Parle au marchand", "Choisis ton cheval", "Monte en selle"};
        final String[] raisons = {CHEVAL_RAISON, null, avecTouche("Siffle-le", ctx.fait("sifflet", null))};
        final String[] relances = {null, "Reparle au marchand de chevaux.", "Clic droit sur ton cheval."};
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
        // The card sent him to found while the refusal waited behind his last click (verif11)
        final String attente = ctx.fait(ATTENTE, null);
        if (attente != null)
        {
            return new Consigne("Attends avant de refonder", "Encore " + attente + ", car tu as quitté ta ville.", null, baguette, null, List.of(), null, null, null,
              ch.nom(), ch.faites(), ch.total(), true, false);
        }
        if (ctx.fait(SORTIE, null) != null)
        {
            final int reste = ctx.nombre(SORTIE);
            final boolean murs = ctx.oui("dansLesMurs");
            return new Consigne(murs ? "Sors de la cité" : "Éloigne-toi de la cité", SORTIE_RAISON,
              murs ? "Sors par le pont-levis, au sud." : ctx.oui(TERRAIN) ? "Suis la flèche jusqu'au terrain dégagé." : "Toutes les directions conviennent.", baguette,
              murs || ctx.oui(TERRAIN) ? null : new Consigne.Compteur(reste, 0, reste > 1 ? "blocs" : "bloc"), List.of(), null, null, AMI, ch.nom(), ch.faites(), ch.total(), false, false);
        }
        if ("nom".equals(ctx.fait("vise", null)))
        {
            return new Consigne("Nomme ta ville", null, "Clic droit sur le bloc posé.", icone.apply("townhall"), null, List.of(), null, null, null, ch.nom(),
              ch.faites(), ch.total(), false, false);
        }
        if (ctx.fait(VOISINE, null) != null && !ctx.oui(TERRAIN))
        {
            final int reste = ctx.nombre(VOISINE);
            return new Consigne("Éloigne-toi de la ville", null, "Toutes les directions conviennent, sauf vers elle.", baguette,
              new Consigne.Compteur(reste, 0, reste > 1 ? "blocs" : "bloc"), List.of(), null, null, AMI, ch.nom(), ch.faites(), ch.total(), false, false);
        }
        final String sceptre = ctx.oui(TERRAIN) ? null : ctx.fait(SCEPTRE, null);
        if (sceptre != null)
        {
            // As the mock-up draws it: no icon, the arrow shows the wand itself; no chapter, it has the same name
            return new Consigne(FONDER_ICI, EN_MAIN.equals(sceptre) ? OUVRE_LE_CATALOGUE : PRENDS_LE_SCEPTRE, null, null, null, List.of(), null, null, null, "",
              0, 0, false, false);
        }
        return new Consigne("Trouve où fonder ta ville", ctx.oui(TERRAIN) ? "Suis la flèche ou choisis ailleurs, puis utilise le sceptre." : "Puis utilise le sceptre de bâtisseur de ton inventaire.",
          ctx.oui(TERRAIN) ? "Suis la flèche, ou fonde ici : sceptre en main, clic droit." : "L'endroit te plaît ? Sceptre en main, clic droit.", baguette,
          null, List.of(), null, null, AMI, ch.nom(), ch.faites(), ch.total(), false, false);
    }

    /**
     * The task an objective was paid for, as the card wrote it last: the success line of the change of task.
     */
    public static String reussite(final Parcours.Objectif o)
    {
        return switch (o.id())
        {
            case Parcours.STOCK -> "Construis un entrepôt";
            case Parcours.DIRIGER -> "Ouvre ton hôtel de ville";
            case Parcours.BINOME -> "Invite ton binôme";
            case Parcours.LOGER -> "Construis " + Parcours.HABITATIONS + " habitations";
            case Parcours.OR -> "Ramasse les couronnes";
            case Parcours.NOURRIR -> "Construis le restaurant";
            case Parcours.NIVEAU2 -> "Améliore l'hôtel de ville";
            case Parcours.GARNISON -> "Recrute " + Parcours.RECRUES + " soldats";
            case Parcours.CAISSES -> "Récolte les caisses";
            case Parcours.DECORATION -> "Construis une décoration";
            case Parcours.TOUR -> "Construis une tour";
            case Parcours.RELAIS -> "Construis un relais";
            case Parcours.VENGEANCE -> "Prends son hôtel de ville";
            default -> o.facultatif() || o.taches().size() != 1 ? o.titre() : o.taches().get(0).texte();
        };
    }
}
