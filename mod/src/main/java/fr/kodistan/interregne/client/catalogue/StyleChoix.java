package fr.kodistan.interregne.client.catalogue;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * The rules of the player's style, without Minecraft ({@code StyleChoixTest}). The client side is {@link ChoixStyle}.
 * <p>
 * Structurize itself draws a style at random at each start of the game, never shown to a player who has not chosen
 * (conception 6.1 and 8.1).
 */
public final class StyleChoix
{
    private StyleChoix()
    {
    }

    /**
     * Whether the gallery opens before the catalogue: no choice of his own here, and no town whose style he takes.
     */
    public static boolean doitChoisir(@Nullable final String choixPerso, final boolean aUneVille)
    {
        return choixPerso == null && !aUneVille;
    }

    /**
     * The style the catalogue must show: his own choice, else his town's, provided the catalogue offers it. Null when
     * neither applies: the selection is left as it is.
     */
    @Nullable
    public static String voulu(@Nullable final String choixPerso, @Nullable final String styleVille, final Collection<String> offerts)
    {
        if (choixPerso != null && offerts.contains(choixPerso))
        {
            return choixPerso;
        }
        if (styleVille != null && offerts.contains(styleVille))
        {
            return styleVille;
        }
        return null;
    }

    /**
     * The pack to switch to now, or null when the selection is already right (or nothing is wanted).
     */
    @Nullable
    public static String aAppliquer(@Nullable final String choixPerso, @Nullable final String styleVille, @Nullable final String selectionne,
      final Collection<String> offerts)
    {
        final String voulu = voulu(choixPerso, styleVille, offerts);
        return voulu == null || voulu.equals(selectionne) ? null : voulu;
    }
}
