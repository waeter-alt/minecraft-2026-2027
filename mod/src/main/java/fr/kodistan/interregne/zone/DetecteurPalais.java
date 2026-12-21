package fr.kodistan.interregne.zone;

import fr.kodistan.interregne.music.CityZone;
import org.jetbrains.annotations.Nullable;

/**
 * Says, tick after tick, whether one player stands in the imperial palace: its platform, and the great stair from its
 * middle up ({@link CityZone#palace()}). Pure logic, one instance per follower: the music has its own
 * ({@code ZoneTracker}), the palace's zone panel will have theirs and read this the way the city panels read
 * {@link DetecteurZone}.
 * <ul>
 *   <li>Into the palace: at once, in the middle of the stair.</li>
 *   <li>Out of it: {@link CityZone#PALACE_HYSTERESIS} blocks past the edge, for {@link #DELAI_SORTIE}.</li>
 *   <li>First look, other dimension, teleport: at once, either way.</li>
 * </ul>
 */
public final class DetecteurPalais
{
    /**
     * Ticks the player has to stay out of the palace before it counts (1 s).
     */
    public static final int DELAI_SORTIE = 20;

    private boolean dedans;
    private boolean vu;
    private String derniereDimension = "";
    private double dernierX;
    private double dernierZ;
    private int attente;

    /**
     * One tick later.
     *
     * @param cite the city's zone, null when the world has none
     * @return whether the player is in the palace
     */
    public boolean update(@Nullable final CityZone cite, final String dimension, final double x, final double z)
    {
        final boolean net = !vu || !dimension.equals(derniereDimension) || Math.hypot(x - dernierX, z - dernierZ) > DetecteurZone.SAUT;
        vu = true;
        derniereDimension = dimension;
        dernierX = x;
        dernierZ = z;
        final boolean ici = cite != null && cite.inPalace(dimension, x, z, !net && dedans);
        if (ici == dedans)
        {
            attente = 0;
        }
        else if (net || ici || ++attente >= DELAI_SORTIE)
        {
            dedans = ici;
            attente = 0;
        }
        return dedans;
    }

    public boolean dedans()
    {
        return dedans;
    }

    /**
     * Back to the start (leaving a world): the next look counts at once.
     */
    public void reset()
    {
        dedans = false;
        vu = false;
        attente = 0;
    }
}
