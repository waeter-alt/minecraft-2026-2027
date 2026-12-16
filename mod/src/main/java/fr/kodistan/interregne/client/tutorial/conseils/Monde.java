package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Contexte;
import fr.kodistan.interregne.client.tutorial.Geste;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

/**
 * The gesture under the crosshair (conception tuto-refonte 3.2 and 8.15), pure: only when there is one to make now.
 * Facts read from {@link Contexte#faits}:
 * <ul>
 * <li>{@code baguette}: {@code main} when the wand is in hand, the hotbar key (« 3 ») when it is in another slot of the
 * bar, absent otherwise;</li>
 * <li>{@code vise}: the building type a right click opens now ({@code townhall}…), or {@code nom} for a town
 * hall block set down whose town is not named yet; {@code viseNom}, its name when it has no article here;</li>
 * <li>{@code cible}: the building type the followed task sends the player into (the world arrow's);</li>
 * <li>{@code caleMonde}: 40 s without opening the wand nor progress (Secours).</li>
 * </ul>
 * The wand's gesture shows in the guided and accompanied acts (found the town, the warehouse), and later only when the
 * player is stuck. Aiming at the building to open always shows its gesture.
 */
public final class Monde
{
    public static final String BAGUETTE = "Ouvrir la baguette";
    public static final String PRENDRE  = "Prendre la baguette";
    public static final String NOMMER   = "Nommer ta ville";

    private Monde()
    {
    }

    @Nullable
    public static Geste geste(final Contexte ctx)
    {
        final String vise = ctx.fait("vise", null);
        if ("nom".equals(vise))
        {
            return Geste.clicDroit(NOMMER);
        }
        // Any building of the town a right click opens now, the target or not (naif-3, 102: the bank with the wand)
        if (vise != null)
        {
            final String nom = nom(vise);
            return Geste.clicDroit("Ouvrir " + (nom.equals(nom("")) ? ctx.fait("viseNom", nom) : nom));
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
        final String baguette = ctx.fait("baguette", null);
        if ("main".equals(baguette))
        {
            return Geste.clicDroit(BAGUETTE);
        }
        if (baguette != null && !baguette.isEmpty())
        {
            return Geste.touche(baguette, PRENDRE);
        }
        return null;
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
