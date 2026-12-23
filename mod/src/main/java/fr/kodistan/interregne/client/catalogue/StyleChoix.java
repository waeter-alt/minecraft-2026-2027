package fr.kodistan.interregne.client.catalogue;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The rules of the player's style, without Minecraft ({@code StyleChoixTest}). The client side is {@link ChoixStyle}.
 * <p>
 * The player's own choice is kept per world (a single-player save) or per server, in one small text file of the game
 * folder: one line {@code <key>=<pack>} each. Structurize itself draws a style at random at each start of the game, never
 * shown to a player who has not chosen (conception 6.1 and 8.1).
 */
public final class StyleChoix
{
    private StyleChoix()
    {
    }

    /**
     * The key of a world: {@code "solo:<save folder>"} in single player, {@code "serveur:<address>"} otherwise; null when
     * neither is known (no world loaded).
     */
    @Nullable
    public static String cle(@Nullable final String dossierSolo, @Nullable final String adresseServeur)
    {
        if (dossierSolo != null && !dossierSolo.isBlank())
        {
            return "solo:" + dossierSolo.strip();
        }
        if (adresseServeur != null && !adresseServeur.isBlank())
        {
            return "serveur:" + adresseServeur.strip().toLowerCase(java.util.Locale.ROOT);
        }
        return null;
    }

    /**
     * Reads the file's lines; a line without {@code =}, or empty on either side, is skipped.
     */
    public static Map<String, String> lire(final String texte)
    {
        final Map<String, String> choix = new LinkedHashMap<>();
        for (final String ligne : texte.split("\\R"))
        {
            final int egal = ligne.lastIndexOf('=');
            if (egal <= 0 || ligne.startsWith("#"))
            {
                continue;
            }
            final String cle = ligne.substring(0, egal).strip();
            final String pack = ligne.substring(egal + 1).strip();
            if (!cle.isEmpty() && !pack.isEmpty())
            {
                choix.put(cle, pack);
            }
        }
        return choix;
    }

    public static String ecrire(final Map<String, String> choix)
    {
        final StringBuilder texte = new StringBuilder("# Style choisi par monde ou serveur (Interrègne)\n");
        choix.forEach((cle, pack) -> texte.append(cle).append('=').append(pack).append('\n'));
        return texte.toString();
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
