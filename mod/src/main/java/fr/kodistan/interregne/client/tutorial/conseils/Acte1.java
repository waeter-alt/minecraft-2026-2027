package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Conseil;
import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

/**
 * The tips of the screens a building goes through (conception tuto-refonte 4, moments 2 to 6, and 10, 13; 8.1, 8.9): the
 * style gallery, the catalogue, the build mode, the town's name. Pure: each reads only the {@link Contexte}.
 * <p>
 * The help fades (3, « L'aide s'efface »): guided while founding the town (a frame at each click, a sentence only where the
 * target's label does not say it), a frame without sentence for the warehouse, then nothing but the stars, unless the
 * player is stuck ({@link Contexte#cale}).
 * <p>
 * Facts read: catalogue {@code categorie} (category shown, {@code CatalogueIndex.Need} name), {@code selection} (card
 * selected), {@code categorieCible} (category of the building asked), {@code nomCible} (its name), {@code ouvrirCible} (the
 * building the task opens); gallery {@code premier}
 * (the first choice) and {@code image} (a picture clicked); build mode {@code pose} (ghost set down), {@code batiment}
 * (type placed), {@code caserneDeborde}, {@code terra} (the terraforming tool is in use),
 * {@code ici} (the tutorial's actions done since this screen opened, {@link #ici}); name {@code vide} (field empty),
 * {@code refus}.
 * <p>
 * The walls planner has no bubble any more: its own line says each step (tuto-interface, lot C). Only the frame on its
 * main button is left.
 */
public final class Acte1
{
    public static final String HDV_CATEGORIE = "Commence par l'hôtel de ville.";
    public static final String ETOILES       = "Les étoiles marquent ce que tes objectifs demandent.";
    public static final String POSER         = "Choisis l'endroit, puis clique.";
    public static final String VALIDER       = "Bien placé ? Construis.";
    public static final String DEBORDE       = "Trop près du bord : rapproche-la de l'hôtel de ville.";
    /** The build mode stays open after the first path (a network is traced in several stretches, conception 8.7). */
    public static final String CHEMIN_LANCE  = "Chemin posé. Continue, ou Échap pour sortir.";
    /** The brush's held gesture: the step's single instruction. */
    public static final String TERRA_POSE    = "Maintiens le clic et glisse sur le sol.";
    /** The first pass ticks the step, whatever the mode and even on ground that needed nothing: no mode is named. */
    public static final String TERRA_FAIT    = "C'est fait. Continue, ou Échap pour sortir.";
    /** Where the path and the terraforming tool are: the catalogue's Aménagements ({@code CatalogueIndex.Need.GROUNDS}). */
    private static final Cartes.Categorie AMENAGEMENTS = new Cartes.Categorie("Aménagements", "GROUNDS");

    private Acte1()
    {
    }

    private static boolean guide(final Contexte ctx)
    {
        return !ctx.ville() || ctx.suit(Parcours.FONDER) && ctx.etat().poses("townhall") == 0;
    }

    // --- Style gallery (moment 2, 8.1) ---

    @Nullable
    public static Conseil style(final Contexte ctx)
    {
        if (!ctx.oui("premier"))
        {
            return null;
        }
        if (!ctx.oui("image"))
        {
            // The whole grid, no arrow: an arrow seemed to pick one style (tour 1, T9)
            return Conseil.cadre("style.images", Anchors.STYLE_CARDS).sansFleche();
        }
        return voile("style.valider", Anchors.STYLE_CHOOSE);
    }

    // --- Catalogue (moments 3, 10) ---

    @Nullable
    public static Conseil catalogue(final Contexte ctx)
    {
        final Parcours.Tache tache = ctx.tache();
        // An action done from a category (path, wall, decoration): its category, then what to press there
        final Cartes.Categorie action = tache == null || tache.type() != Parcours.Tache.Type.ACTION || guide(ctx) ? null : categorieAction(tache.cle());
        if (action != null)
        {
            return actionAuCatalogue(ctx, tache.cle(), action);
        }
        final boolean aBatir = guide(ctx) || ctx.batirAuCatalogue();
        if (!aBatir)
        {
            // A building to open (harvest, recruit, upgrade…): its category, its starred card, then « Ouvrir » (hesitation 3:
            // « ouvre-la depuis la baguette » had no frame before the card was chosen)
            final String ouvrir = ctx.fait("ouvrirCible", null);
            // Only once stuck, with its sentence: a bare frame on « Fondamentaux » during « Ramasse l'or » read as another
            // order than the card's (naif-3, 078). The card keeps its star and its « Ouvrir »
            if (ouvrir == null || !ctx.cale())
            {
                return null;
            }
            if (ouvrir.equals(ctx.fait("selection", "")))
            {
                return Conseil.cadre("cat.ouvrir", Anchors.CATALOGUE_OPEN);
            }
            final String categorie = ctx.fait("categorieOuvrir", null);
            if (categorie != null && !categorie.equals(ctx.fait("categorie", "")))
            {
                return ctx.cale() ? Conseil.sur("cat.ouvrir.categorie", Anchors.category(categorie), aOuvrir(ctx))
                         : Conseil.cadre("cat.ouvrir.categorie", Anchors.category(categorie));
            }
            return Conseil.cadre("cat.ouvrir.carte", Anchors.card(ouvrir));
        }
        final String type = guide(ctx) ? "townhall" : tache.cle();
        final String categorie = ctx.fait("categorieCible", null);
        final String shown = ctx.fait("categorie", "");
        final String selection = ctx.fait("selection", "");
        final String carte = Anchors.card(type);
        final boolean dansCategorie = categorie != null && categorie.equals(shown);
        if (guide(ctx))
        {
            if (!dansCategorie && categorie != null)
            {
                return Conseil.guide("cat.fonder.categorie", Anchors.category(categorie), HDV_CATEGORIE);
            }
            if (!type.equals(selection))
            {
                return voile("cat.fonder.carte", carte);
            }
            return voile("cat.fonder.placer", Anchors.CATALOGUE_PLACE);
        }
        // The frames category, then card, come back for each type the town never placed (tour 1, T5), whatever the act: the
        // barracks had none while the wall and the decoration right after had theirs (naif-2, 100)
        final boolean accompagne = ctx.suit(Parcours.STOCK) || ctx.suivi() != null && ctx.etat().poses(type) == 0;
        if (ctx.cale())
        {
            // Secours: a frame and a sentence, whatever the step
            if (!dansCategorie && categorie != null)
            {
                return Conseil.sur("cat.secours.categorie", Anchors.category(categorie), ouEst(ctx));
            }
            if (!type.equals(selection))
            {
                return Conseil.sur("cat.secours.carte", carte, ETOILES);
            }
            return Conseil.cadre("cat.secours.placer", Anchors.CATALOGUE_PLACE);
        }
        if (accompagne)
        {
            if (!dansCategorie && categorie != null)
            {
                return Conseil.cadre("cat.stock.categorie", Anchors.category(categorie));
            }
            if (!type.equals(selection))
            {
                return Conseil.cadre("cat.stock.carte", carte);
            }
        }
        return null;
    }

    @Nullable
    private static Cartes.Categorie categorieAction(final String cle)
    {
        return cle.equals(Parcours.TERRASSEMENT) ? AMENAGEMENTS : Cartes.CATEGORIE_ACTION.get(cle);
    }

    /**
     * The terraforming, the path, the wall and the decoration start from a category: a frame on it, then on what to press
     * there (the path's card, the terraforming tool's, « Tracer la muraille », any decoration then « Placer »). Stuck, the
     * category's frame gets its sentence.
     */
    @Nullable
    private static Conseil actionAuCatalogue(final Contexte ctx, final String cle, final Cartes.Categorie categorie)
    {
        if (!categorie.id().equals(ctx.fait("categorie", "")))
        {
            final String ancre = Anchors.category(categorie.id());
            return ctx.cale() ? Conseil.sur("cat.action.categorie", ancre, nomAction(cle) + " : dans « " + categorie.nom() + " ».")
                     : Conseil.cadre("cat.action.categorie", ancre);
        }
        return switch (cle)
        {
            case Parcours.CHEMIN -> ctx.visible(Anchors.CATALOGUE_PATH) ? Conseil.cadre("cat.chemin", Anchors.CATALOGUE_PATH) : null;
            case Parcours.TERRASSEMENT -> ctx.visible(Anchors.CATALOGUE_TERRA) ? Conseil.cadre("cat.terra", Anchors.CATALOGUE_TERRA) : null;
            case Parcours.MURAILLE -> ctx.visible(Anchors.CATALOGUE_WALL_TRACE) ? Conseil.cadre("cat.muraille", Anchors.CATALOGUE_WALL_TRACE) : null;
            // Any decoration will do (« Choisis celle qui te plaît »): the whole grid, without an arrow picking one
            default -> ctx.fait("selection", "").isEmpty() ? Conseil.cadre("cat.decoration.carte", Anchors.CATALOGUE_LIST).sansFleche()
                         : Conseil.cadre("cat.decoration.placer", Anchors.CATALOGUE_PLACE);
        };
    }

    static String nomAction(final String cle)
    {
        return switch (cle)
        {
            case Parcours.CHEMIN -> "Le chemin";
            case Parcours.TERRASSEMENT -> "La terraformation";
            case Parcours.MURAILLE -> "La muraille";
            default -> "Les décorations";
        };
    }

    /** The building stands already: « Entrepôt : dans … » read as one still to build (contre-visite 3). */
    private static String aOuvrir(final Contexte ctx)
    {
        final String nom = ctx.fait("nomCible", null);
        final String categorie = ctx.fait("nomCategorie", null);
        return nom != null && categorie != null ? nom + ", à ouvrir dans « " + categorie + " »." : ETOILES;
    }

    private static String ouEst(final Contexte ctx)
    {
        final String nom = ctx.fait("nomCible", null);
        final String categorie = ctx.fait("nomCategorie", null);
        return nom != null && categorie != null ? nom + " : dans « " + categorie + " »." : ETOILES;
    }

    /**
     * A guided frame without sentence: the veil stays, the target's own label says what to do.
     */
    private static Conseil voile(final String id, final String ancre)
    {
        return new Conseil(id, Conseil.Zone.ancre(ancre), null, null, false, true);
    }

    // --- Build mode (moments 4, 5, 13; 8.9) ---

    public static final String MAISONS = "pose.maisons";
    // The keys are not repeated: the mode's own « Raccourcis » sheet lists them beside the bubble

    @Nullable
    public static Conseil construction(final Contexte ctx)
    {
        if (ctx.oui("regarde"))
        {
            // He watches his building go up, as long as he likes: the dock says how to leave, the next step waits for that
            return null;
        }
        final boolean pose = ctx.oui("pose");
        final String batiment = ctx.fait("batiment", "");
        if (ctx.oui("caserneDeborde"))
        {
            return new Conseil("pose.deborde", null, DEBORDE, null, false, false, false, true);
        }
        final Parcours.Tache tache = ctx.tache();
        if (ctx.oui("terra"))
        {
            return terra(ctx);
        }
        // The first path is launched and the mode stays open: said here, the HUD is not drawn under a screen (8.7)
        if ((ctx.visible(Anchors.BUILD_PATH_HINT) || ctx.visible(Anchors.BUILD_PATH_CONFIRM)) && ici(ctx, Parcours.CHEMIN))
        {
            return new Conseil("pose.chemin.lance", null, CHEMIN_LANCE, null, true, false);
        }
        // The path traced by hand: a click on the ground at each end, then its « Valider » (the dock says each step)
        if (action(tache, Parcours.CHEMIN))
        {
            if (ctx.visible(Anchors.BUILD_PATH_CONFIRM))
            {
                return Conseil.cadre("pose.chemin.valider", Anchors.BUILD_PATH_CONFIRM);
            }
            // The dock's line says each click (« Clique le début du chemin »…)
            if (ctx.visible(Anchors.BUILD_PATH_HINT))
            {
                return null;
            }
        }
        if (ctx.visible(Anchors.BUILD_PATH_CONFIRM) || ctx.visible(Anchors.BUILD_PATH_HINT))
        {
            // A path traced outside its lesson: nothing to say about where to place a building
            return null;
        }
        if (action(tache, Parcours.DECORE) && pose && ctx.visible(Anchors.BUILD_CONFIRM))
        {
            return Conseil.cadre("pose.decoration.valider", Anchors.BUILD_CONFIRM);
        }
        if (ctx.oui("refuse"))
        {
            // « Choisis l'endroit, puis clique » over a spot in red
            return null;
        }
        if (guide(ctx) && (batiment.isEmpty() || batiment.equals("townhall")))
        {
            if (pose && !ctx.visible(Anchors.BUILD_CONFIRM))
            {
                // The spot is refused: the grey button says why
                return null;
            }
            return pose ? Conseil.sur("pose.fonder.valider", Anchors.BUILD_DOCK, VALIDER)
                     : new Conseil("pose.fonder.choisir", null, POSER, null, false, false);
        }
        // No bubble for the houses' series: it covered the ghost being placed (naif-3, 074); the dock says « Encore 4 : clique
        // pour poser » and the sheet keeps the count
        if (ctx.cale())
        {
            return new Conseil("pose.secours", null, POSER, null, false, false);
        }
        return null;
    }

    /**
     * The terraforming tool, while « Aplanis une zone » is still to do (followed or not: the tool is where it is done):
     * the held gesture in one sentence, nothing else (the ground changes under the cursor, there is nothing to validate).
     * Once done, the mode stays open and says so.
     */
    @Nullable
    private static Conseil terra(final Contexte ctx)
    {
        if (ici(ctx, Parcours.TERRASSEMENT))
        {
            return new Conseil("pose.terra.fait", null, TERRA_FAIT, null, true, false);
        }
        return ctx.ouvert(Parcours.TERRAFORMATION) ? new Conseil("pose.terra", null, TERRA_POSE, null, false, false) : null;
    }

    /**
     * Whether this action of the tutorial was done since the screen opened (fact {@code ici}: the ids, comma separated).
     */
    static boolean ici(final Contexte ctx, final String action)
    {
        return java.util.List.of(ctx.fait("ici", "").split(",")).contains(action);
    }

    // --- The walls planner (bloc B: « Dresse une muraille ») ---

    /**
     * The walls planner, while « Dresse une muraille » is followed. Fact {@code etape} (WallPlannerScreen.etapeTuto):
     * only {@code pret} is read. Each step of the trace is said by the planner's own line (« Clique pour ajouter une tour.
     * Reclique la dernière pour finir. »): a bubble repeated it.
     */
    @Nullable
    public static Conseil muraille(final Contexte ctx)
    {
        if (!action(ctx.tache(), Parcours.MURAILLE))
        {
            return null;
        }
        return "pret".equals(ctx.fait("etape", "")) && ctx.visible(Anchors.WALL_PLAN_BUILD) ? Conseil.cadre("muraille.construire", Anchors.WALL_PLAN_BUILD) : null;
    }

    // --- The Relais: the imperial road, then its three trades ---

    /** « Envoyer une caravane », on the page « Route ouverte ! » ({@code PageRoute.ANCHOR_OUVERTE}). */
    static final String RELAIS_OUVERTE = Anchors.PREFIX_RELAIS + "ouverte";

    /**
     * The Relais' window, click by click: one frame, on the first click not made yet. The window marks a target only while
     * it is to be clicked (a tab or a pane not open, a crate or an item in stock not chosen, a button that is not greyed):
     * nothing marked, nothing framed. Each button says what it does: no sentence.
     */
    @Nullable
    public static Conseil relais(final Contexte ctx)
    {
        final Parcours.Tache tache = tacheDuRelais(ctx);
        if (tache == null || tache.type() != Parcours.Tache.Type.ACTION)
        {
            return null;
        }
        final String ancre = switch (tache.cle())
        {
            case Parcours.ROUTE -> premier(ctx, Anchors.RELAIS_ONGLET_EMPIRE, Anchors.RELAIS_ROUTE);
            case Parcours.ACHAT_CAISSE -> comptoir(ctx, Anchors.RELAIS_VOLET_ACHETER);
            case Parcours.VENTE_CAISSE -> comptoir(ctx, Anchors.RELAIS_VOLET_VENDRE);
            case Parcours.VENTE_OBJET -> premier(ctx, Anchors.RELAIS_ONGLET_VENTES, Anchors.RELAIS_OBJET, Anchors.RELAIS_CARGAISON);
            default -> null;
        };
        return ancre == null ? null : Conseil.cadre(ancre, ancre);
    }

    /**
     * The task the window guides: the card's, or, while the course is elsewhere (a Relais built early), the first trade the
     * player can do here. The Relais' own screen has just told him to open the road.
     */
    @Nullable
    private static Parcours.Tache tacheDuRelais(final Contexte ctx)
    {
        if (ctx.suivi() != null && Parcours.ou(ctx.suivi().id()) != null)
        {
            return ctx.tache();
        }
        for (final String id : java.util.List.of(Parcours.ROUTE_IMPERIALE, Parcours.ACHAT_CAISSE, Parcours.VENTE_CAISSE, Parcours.VENTE_OBJET))
        {
            if (ctx.ouvert(id))
            {
                return Parcours.tache(Parcours.byId(id), ctx.etat());
            }
        }
        return null;
    }

    @Nullable
    private static String comptoir(final Contexte ctx, final String volet)
    {
        final String avant = premier(ctx, Anchors.RELAIS_ONGLET_EMPIRE, RELAIS_OUVERTE, volet);
        // The caravan cannot leave (contracts full, no purse): the reason is written under the button, choosing a crate leads nowhere
        return avant != null || !ctx.visible(Anchors.RELAIS_ENVOYER) ? avant : premier(ctx, Anchors.RELAIS_CAISSE, Anchors.RELAIS_ENVOYER);
    }

    @Nullable
    private static String premier(final Contexte ctx, final String... ancres)
    {
        for (final String each : ancres)
        {
            if (ctx.visible(each))
            {
                return each;
            }
        }
        return null;
    }

    /** The kitchen's recipes: the dish the server proposes, then « Activer », until the town's first dish is lit. */
    @Nullable
    public static Conseil cuisine(final Contexte ctx)
    {
        final String ancre = ctx.etat().actions().contains(Parcours.PLAT) ? null : premier(ctx, Anchors.CUISINE_ACTIVER, Anchors.CUISINE_PLAT);
        return ancre == null ? null : Conseil.cadre(ancre, ancre);
    }

    private static boolean action(@Nullable final Parcours.Tache tache, final String id)
    {
        return tache != null && tache.type() == Parcours.Tache.Type.ACTION && tache.cle().equals(id);
    }

    // --- The town's name (moment 6) ---

    @Nullable
    public static Conseil nom(final Contexte ctx)
    {
        if (ctx.oui("refus"))
        {
            return null;
        }
        if (ctx.oui("vide"))
        {
            return Conseil.cadre("nom.champ", Anchors.TOWN_NAME_FIELD);
        }
        return Conseil.cadre("nom.fonder", Anchors.TOWN_NAME_CONFIRM);
    }
}
