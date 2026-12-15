package fr.kodistan.interregne.client.tutorial;

import org.jetbrains.annotations.Nullable;

/**
 * The gesture to make now in the world (conception tuto-refonte 3.2): a mouse button or a key, and four words. Chosen by a
 * pure function of the state ({@code conseils.Monde}), drawn under the crosshair by {@link GesteHud}.
 *
 * @param souris the mouse button to light, or null for a key
 * @param touche the key's label (« 1 »), or null for the mouse
 * @param texte  what it does, in a few words
 */
public record Geste(@Nullable Souris souris, @Nullable String touche, String texte)
{
    public enum Souris
    {
        GAUCHE, DROIT
    }

    public static Geste clicDroit(final String texte)
    {
        return new Geste(Souris.DROIT, null, texte);
    }

    public static Geste touche(final String touche, final String texte)
    {
        return new Geste(null, touche, texte);
    }
}
