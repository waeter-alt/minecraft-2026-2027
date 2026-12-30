package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.Geste;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

/**
 * The gesture under the crosshair (conception tuto-refonte 3.2 and 8.15), pure: only when there is one to make now.
 * Facts read from {@link Contexte#faits}:
 * <ul>
 * <li>{@code baguette}: {@code main} when the wand is in hand, the key that leads to it otherwise (« 3 » for its slot
 * of the bar, the inventory's, the hands' swap), absent without a wand;</li>
 * <li>{@code vise}: the building type a right click opens now ({@code townhall}…), or {@code nom} for a town
 * hall block set down whose town is not named yet; {@code viseNom}, its name when it has no article here;</li>
 * <li>{@code cible}: the building type the followed task sends the player into (the world arrow's);</li>
 * <li>{@code caleMonde}: 40 s without opening the wand nor progress (Secours);</li>
 * <li>{@code sceptre}: set once the player may found where he stands (Cartes.SCEPTRE): the card then says the click;</li>
 * <li>{@code sortieCite}: the blocks left before the player without a town is far enough from the imperial city.</li>
 * </ul>
 * The wand's gesture shows in the guided and accompanied acts (found the town: only once in hand; the warehouse), and later only when the
 * player is stuck. Aiming at the building to open always shows its gesture; without the wand in hand, a task that sends into a
 * building invites to take it, since the walls open with it only (R33).
 */
public final class Monde
{
    public static final String BAGUETTE = "Utiliser le sceptre";
    public static final String PRENDRE  = "Prendre le sceptre";
    public static final String NOMMER   = "Nommer ta ville";
    public static final String PARLER   = "Parler";

    private Monde()
    {
    }

    @Nullable
    public static Geste geste(final Contexte ctx)
    {
        if (ctx.fait(Cartes.CHEVAL, null) != null)
        {
            return ctx.oui("marchand") ? Geste.clicDroit(PARLER) : null;
        }
        final String vise = ctx.fait("vise", null);
        if ("nom".equals(vise))
        {
            return Geste.clicDroit(NOMMER);
        }
        // A site or the enemy to wait for: opening anything is not the step (T2)
        if (ctx.oui("attente"))
        {
            return null;
        }
        // Any building of the town a right click opens now, the target or not (naif-3, 102: the bank with the wand)
        if (vise != null)
        {
            final String nom = nom(vise);
            final Geste ouvrir = Geste.clicDroit("Ouvrir " + (nom.equals(nom("")) ? ctx.fait("viseNom", nom) : nom));
            // Loud only for the building the task asks
            return vise.equals(ctx.fait("cible", null)) || vise.equals("relais_commercial") && routeImperiale(ctx) ? ouvrir : ouvrir.enDiscret();
        }
        // Still in the imperial city's ring: no town hall can stand here, the card and the arrow lead out first
        if (!ctx.ville() && ctx.fait(Cartes.SORTIE, null) != null)
        {
            return null;
        }
        // Far from home there is nothing to place (« Prendre le sceptre », 245 blocks away)
        if (ctx.oui("loin"))
        {
            return null;
        }
        final String baguette = ctx.fait("baguette", null);
        final boolean aPrendre = baguette != null && !baguette.isEmpty() && !"main".equals(baguette);
        if (aPrendre && envoieDansUnBatiment(ctx))
        {
            return Geste.touche(baguette, PRENDRE);
        }
        final boolean aBatir = !ctx.ville() || ctx.batirAuCatalogue();
        if (!aBatir)
        {
            return null;
        }
        final boolean aide = !ctx.ville() || ctx.suit(Parcours.FONDER) || ctx.suit(Parcours.STOCK) || ctx.oui("caleMonde");
        if (!aide)
        {
            return null;
        }
        // The card says « Clic droit : le catalogue »: not twice
        if (!ctx.ville() && ctx.fait(Cartes.SCEPTRE, null) != null)
        {
            return null;
        }
        if ("main".equals(baguette))
        {
            return Geste.clicDroit(BAGUETTE);
        }
        // Before the town the player looks for his spot: the card names the wand, nothing presses him to take it out
        if (ctx.ville() && aPrendre)
        {
            return Geste.touche(baguette, PRENDRE);
        }
        return null;
    }

    /**
     * Whether the followed task is done in the window of a building of his own town. The messenger is spoken to whatever he
     * holds, and the rival's town hall never opens; the imperial road is opened from the Relais, which no arrow shows.
     */
    private static boolean envoieDansUnBatiment(final Contexte ctx)
    {
        final String cible = ctx.fait("cible", null);
        return ctx.ville() && (cible != null && !cible.equals(Cartes.MESSAGER) && !cible.equals(Cartes.RIVALE)
                                 || routeImperiale(ctx));
    }

    private static boolean routeImperiale(final Contexte ctx)
    {
        return ctx.tache() != null && Parcours.ROUTE.equals(ctx.tache().cle());
    }

    /**
     * The pronoun standing for the building (« ouvre-la »): « la » for the feminine ones, else « le ».
     */
    public static String pronom(final String type)
    {
        return nom(type).startsWith("la ") || java.util.Set.of("combatacademy", "residence").contains(type) ? "la" : "le";
    }

    /**
     * The building's name alone, capitalised, as the arrow's label writes it (« Académie »).
     */
    public static String titre(final String type)
    {
        final String nom = nom(type);
        final String seul = nom.startsWith("l'") ? nom.substring(2) : nom.substring(nom.indexOf(' ') + 1);
        return Character.toUpperCase(seul.charAt(0)) + seul.substring(1);
    }

    /**
     * The building with its article, as the gestures and the bubbles say it.
     */
    public static String nom(final String type)
    {
        return switch (type)
        {
            case "townhall" -> "l'hôtel de ville";
            case "warehouse" -> "l'entrepôt";
            case Cartes.MESSAGER -> "le messager";
            case "mine_couronnes" -> "la mine";
            case "depot_regional" -> "le dépôt";
            case "banque_regionale" -> "la banque";
            case "combatacademy" -> "l'académie";
            case "barracks" -> "la caserne";
            case "residence" -> "l'habitation";
            case "chickenherder" -> "le poulailler";
            case "cook" -> "le restaurant";
            case "farmer" -> "la ferme";
            case "lumberjack" -> "le bûcheron";
            case "guardtower" -> "la tour de garde";
            case "tavern" -> "la taverne";
            case "relais_commercial" -> "le relais commercial";
            default -> "le bâtiment";
        };
    }
}
