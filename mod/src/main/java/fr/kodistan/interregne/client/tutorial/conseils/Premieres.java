package fr.kodistan.interregne.client.tutorial.conseils;

import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Conseil;
import fr.kodistan.interregne.client.tutorial.Contexte;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The first openings (conception tuto-refonte 4, « Plus tard, à la première ouverture »): ONE bubble per screen, once per
 * player, never a series, and only for what the screen does not show by itself (a hidden function, where to act). Each
 * sentence was checked in the game's code (sources in the comments). Pure.
 */
public final class Premieres
{
    /**
     * Building type → its first-opening bubble: anchor (null for none) and sentence.
     */
    record Texte(@Nullable String ancre, String texte)
    {
    }

    static final Map<String, Texte> BATIMENTS = Map.of(
      // GarrisonBody: guards are bought at the Académie (« Recruter un légionnaire »)
      "barracks", new Texte(Anchors.HUT_BODY, "Recrute tes légionnaires à l'académie."),
      // MineColonies tavern: visitors recruitable for what they ask
      "tavern", new Texte(null, "Parle aux visiteurs : ils peuvent rejoindre ta ville."));

    private Premieres()
    {
    }

    /**
     * The first-opening bubble of a building window, or null.
     */
    @Nullable
    public static Conseil batiment(final Contexte ctx, final String type)
    {
        final String id = "premiere." + type;
        final Texte texte = BATIMENTS.get(type);
        if (texte == null || ctx.vu(id) || texte.ancre() != null && !ctx.visible(texte.ancre()))
        {
            return null;
        }
        return Conseil.premiere(id, texte.ancre(), texte.texte());
    }
}
