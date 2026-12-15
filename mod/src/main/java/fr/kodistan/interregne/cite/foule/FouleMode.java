package fr.kodistan.interregne.cite.foule;

/**
 * The measuring switch (dev only): {@code -Dinterregne.fouleEntites=true} puts the old crowd of entities back, strollers
 * included, and the server then sends no crowd to the clients. It exists so a world "before" costs the server what the
 * old crowd cost; a world for players never sets it.
 */
public final class FouleMode
{
    public static final String PROPRIETE = "interregne.fouleEntites";

    private FouleMode()
    {
    }

    /** Read every time, so a GameTest or a JUnit can flip it. */
    public static boolean entites()
    {
        return Boolean.getBoolean(PROPRIETE);
    }
}
