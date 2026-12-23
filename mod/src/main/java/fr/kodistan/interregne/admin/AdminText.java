package fr.kodistan.interregne.admin;

import org.jetbrains.annotations.Nullable;

/**
 * Cleaning of the texts an admin types (the announcement), pure so it is tested alone.
 */
public final class AdminText
{
    public static final int TITRE_MAX = 60;
    public static final int TEXTE_MAX = 180;

    private AdminText()
    {
    }

    /**
     * Line breaks become spaces, formatting codes ({@code §x}) and other control characters go, runs of spaces shrink to
     * one, the ends are trimmed, then the text is cut to {@code max}.
     */
    public static String clean(@Nullable final String raw, final int max)
    {
        if (raw == null)
        {
            return "";
        }
        final StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++)
        {
            final char c = raw.charAt(i);
            if (c == '§')
            {
                i++;
                continue;
            }
            if (c == '\n' || c == '\r' || c == '\t' || Character.isISOControl(c))
            {
                out.append(' ');
                continue;
            }
            out.append(c);
        }
        String text = out.toString().replaceAll(" {2,}", " ").trim();
        if (text.length() > max)
        {
            text = text.substring(0, max).trim();
        }
        return text;
    }
}
