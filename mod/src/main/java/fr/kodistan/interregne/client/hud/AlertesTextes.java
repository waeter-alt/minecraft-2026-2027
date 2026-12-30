package fr.kodistan.interregne.client.hud;

import fr.kodistan.interregne.colony.AlerteGenre;

/** The words of the Intendance's banner, as the validated mock-up writes them. Pure: {@code AlertesTextesTest}. */
final class AlertesTextes
{
    static final String AVANT_TOUCHE = "Appuie sur";
    /** Without a key, or while it opens another page (a war, a proposal), the page is reached from the town hall. */
    static final String SANS_TOUCHE = "Va à l'hôtel de ville";

    private static final String[] NOMBRES = {"Un", "Deux", "Trois", "Quatre", "Cinq", "Six", "Sept", "Huit", "Neuf", "Dix"};

    private AlertesTextes()
    {
    }

    static String titre(final AlerteGenre genre, final int n)
    {
        final boolean un = n <= 1;
        final String nombre = un ? NOMBRES[0] : n <= NOMBRES.length ? NOMBRES[n - 1] : Integer.toString(n);
        return nombre + switch (genre)
        {
            case MALADE -> un ? " habitant est malade !" : " habitants sont malades !";
            case FAIM -> un ? " habitant a faim !" : " habitants ont faim !";
            case OUTIL -> un ? " ouvrier attend un outil !" : " ouvriers attendent un outil !";
        };
    }

    static String apresTouche(final AlerteGenre genre, final int n)
    {
        return (n <= 1 ? "pour le " : "pour les ") + switch (genre)
        {
            case MALADE -> "soigner.";
            case FAIM -> "nourrir.";
            case OUTIL -> "livrer.";
        };
    }

    /** The badge's figure. */
    static String pastille(final int n)
    {
        return n > 9 ? "9+" : Integer.toString(n);
    }
}
