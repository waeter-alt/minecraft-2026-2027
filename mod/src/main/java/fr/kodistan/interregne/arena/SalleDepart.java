package fr.kodistan.interregne.arena;

import java.util.Locale;

/**
 * The four starting rooms of every arena, told apart by the side of the arena they hang on: the same colour for the same
 * side in the seven arenas, on the flag of the roof, the respawn screen and the marks.
 */
public enum SalleDepart
{
    EST("Salle jaune", 0xFFD23F),
    SUD("Salle rouge", 0xFF5A48),
    OUEST("Salle verte", 0x8BE04E),
    NORD("Salle bleue", 0x5FA8FF);

    private final String nom;
    private final int rgb;

    SalleDepart(final String nom, final int rgb)
    {
        this.nom = nom;
        this.rgb = rgb;
    }

    public String nom()
    {
        return nom;
    }

    /** Without alpha. */
    public int rgb()
    {
        return rgb;
    }

    /** @param cote the {@code cote} of the arena file: est, sud, ouest or nord */
    public static SalleDepart du(final String cote)
    {
        return valueOf(cote.toUpperCase(Locale.ROOT));
    }
}
