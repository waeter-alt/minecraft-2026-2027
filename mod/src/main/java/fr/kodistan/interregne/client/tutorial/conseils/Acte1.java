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
 * The help fades (3, « L'aide s'efface »): guided while founding the town (frame and sentence at each click), a frame without
 * sentence for the warehouse, then nothing but the stars, unless the player is stuck ({@link Contexte#cale}).
 * <p>
 * Facts read: catalogue {@code categorie} (category shown, {@code CatalogueIndex.Need} name), {@code selection} (card
 * selected), {@code categorieCible} (category of the building asked), {@code nomCible} (its name); gallery {@code premier}
 * (the first choice) and {@code image} (a picture clicked); build mode {@code pose} (ghost set down), {@code batiment}
 * (type placed), {@code caserneDeborde}; name {@code vide} (field empty), {@code refus}.
 */
public final class Acte1
{
    public static final String STYLE_IMAGES  = "Choisis le style qui te plaît.";
    public static final String STYLE_VALIDER = "Valide ton choix ici.";
    public static final String HDV_CATEGORIE = "Commence par l'hôtel de ville.";
    public static final String HDV_CARTE     = "Le voici. Clique sur sa carte.";
    public static final String PLACER        = "Clique sur Placer.";
    public static final String ETOILES       = "Les étoiles marquent ce que tes objectifs demandent.";
    public static final String POSER         = "Choisis l'endroit, puis clique.";
    public static final String VALIDER       = "Bien placé ? Valide. Sinon, Reprendre.";
    public static final String DEBORDE       = "Trop près du bord : rapproche-la de l'hôtel de ville.";
    public static final String NOM_FONDER    = "Valide ici, ou appuie sur Entrée.";
    public static final String PREMIER_CATALOGUE = "Choisis une catégorie, puis un bâtiment, puis Placer.";
    public static final String PREMIER_POSE  = "Clique sur le sol pour poser, puis valide.";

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
            return Conseil.sur("style.images", Anchors.STYLE_CARDS, STYLE_IMAGES).sansFleche();
        }
        return Conseil.guide("style.valider", Anchors.STYLE_CHOOSE, STYLE_VALIDER);
    }

    // --- Catalogue (moments 3, 10) ---

    @Nullable
    public static Conseil catalogue(final Contexte ctx)
    {
        final Parcours.Tache tache = ctx.tache();
        final boolean aBatir = guide(ctx) || ctx.batirAuCatalogue();
        if (!aBatir)
        {
            return premiereCatalogue(ctx);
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
                return Conseil.guide("cat.fonder.carte", carte, HDV_CARTE);
            }
            return Conseil.guide("cat.fonder.placer", Anchors.CATALOGUE_PLACE, PLACER);
        }
        // The frames category → card come back for each type of act 2 the town never placed (tour 1, T5)
        final boolean accompagne = ctx.suit(Parcours.STOCK)
          || ctx.suivi() != null && ctx.suivi().acte() == Parcours.Acte.NIVEAU_2 && ctx.etat().poses(type) == 0;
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
            return Conseil.sur("cat.secours.placer", Anchors.CATALOGUE_PLACE, PLACER);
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
            return null;
        }
        return premiereCatalogue(ctx);
    }

    private static String ouEst(final Contexte ctx)
    {
        final String nom = ctx.fait("nomCible", null);
        final String categorie = ctx.fait("nomCategorie", null);
        return nom != null && categorie != null ? nom + " : dans « " + categorie + " »." : ETOILES;
    }

    /**
     * The catalogue's first opening for a player who never was guided in it (a second player of a town, 8.5).
     */
    @Nullable
    private static Conseil premiereCatalogue(final Contexte ctx)
    {
        if (ctx.vu(Premieres.CATALOGUE))
        {
            return null;
        }
        return Conseil.premiere(Premieres.CATALOGUE, Anchors.CATALOGUE_CATEGORIES, PREMIER_CATALOGUE);
    }

    // --- Build mode (moments 4, 5, 13; 8.9) ---

    public static final String MAISONS = "pose.maisons";
    // The keys are not repeated: the mode's own « Raccourcis » sheet lists them beside the bubble

    @Nullable
    public static Conseil construction(final Contexte ctx)
    {
        final boolean pose = ctx.oui("pose");
        final String batiment = ctx.fait("batiment", "");
        if (ctx.oui("caserneDeborde"))
        {
            return new Conseil("pose.deborde", null, DEBORDE, null, false, false, false, true);
        }
        if (guide(ctx) && (batiment.isEmpty() || batiment.equals("townhall")))
        {
            return pose ? Conseil.sur("pose.fonder.valider", Anchors.BUILD_DOCK, VALIDER)
                     : new Conseil("pose.fonder.choisir", null, POSER, null, false, false);
        }
        // The town's real count (its view, sites included), never the tutorial's last word: « Encore 4 » was said with three
        // left (tour 1, T8). Unknown: nothing said
        final int maisons = ctx.nombre("maisons");
        if (batiment.equals("residence") && maisons >= 1 && maisons < Parcours.HABITATIONS && ctx.ouvert(Parcours.LOGER) && !pose && !ctx.vu(MAISONS))
        {
            final int reste = Parcours.HABITATIONS - maisons;
            // The count itself is on the build mode's sheet (« Habitations : n / 5 »): the bubble only says what to do
            // Once for the series, not a new bubble at each house (naif-2)
            return new Conseil(MAISONS, null, reste == 1 ? "Encore une." : "Encore " + reste + " : place-les à la suite.", null, false, false, true, false);
        }
        if (ctx.cale())
        {
            return new Conseil("pose.secours", null, POSER, null, false, false);
        }
        if (!ctx.vu(Premieres.CONSTRUCTION) && !pose)
        {
            return new Conseil(Premieres.CONSTRUCTION, null, PREMIER_POSE, null, true, false, true, false);
        }
        return null;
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
        return Conseil.sur("nom.fonder", Anchors.TOWN_NAME_CONFIRM, NOM_FONDER);
    }
}
