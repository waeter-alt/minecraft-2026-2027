package fr.kodistan.interregne.zone;

import fr.kodistan.interregne.music.CityZone;
import org.jetbrains.annotations.Nullable;

/**
 * Says, tick after tick, in which {@link ZoneImperiale} one player stands, without hesitating at the limits: leaving a zone
 * takes a few blocks more than entering it, and the change has to last. Pure logic, one instance per follower: the music
 * has its own, the zone panels will have theirs.
 * <ul>
 *   <li>Into the city: at once, on its edge (Duncan's rule, three quarters across the bridge).</li>
 *   <li>Out of the city: {@link CityZone#HYSTERESIS} blocks past the edge, for {@link #DELAI_CITE}.</li>
 *   <li>Domain and wide world: the limit to enter the domain, {@link #MARGE_DOMAINE} blocks past it to leave it, for
 *   {@link #DELAI_DOMAINE} either way.</li>
 *   <li>First look, other dimension, teleport: at once.</li>
 * </ul>
 */
public final class DetecteurZone
{
    /**
     * Blocks past the domain's limit before the player counts as out of it.
     */
    public static final int MARGE_DOMAINE = 24;
    /**
     * Ticks the player has to stay out of the city before it counts (1 s).
     */
    public static final int DELAI_CITE = 20;
    /**
     * Ticks the player has to stay across the domain's limit before it counts (2 s).
     */
    public static final int DELAI_DOMAINE = 40;
    /**
     * A step this long in one tick is a teleport: a horse at full gallop makes less than one block, an elytra less than four.
     */
    public static final double SAUT = 16;

    private ZoneImperiale zone = ZoneImperiale.AUCUNE;
    private boolean vu;
    private String derniereDimension = "";
    private double dernierX;
    private double dernierZ;
    private int attente;

    /**
     * One tick later.
     *
     * @param cite      the city's zone, null when the world has none
     * @param exclusion the domain's depth around the city, in blocks; 0 for no domain
     */
    public ZoneImperiale update(@Nullable final CityZone cite, final String dimension, final double x, final double z, final int exclusion)
    {
        final boolean net = !vu || !dimension.equals(derniereDimension) || Math.hypot(x - dernierX, z - dernierZ) > SAUT;
        vu = true;
        derniereDimension = dimension;
        dernierX = x;
        dernierZ = z;
        final ZoneImperiale ici = position(cite, dimension, x, z, exclusion, net ? ZoneImperiale.AUCUNE : zone);
        if (ici == zone)
        {
            attente = 0;
        }
        else if (net || ici == ZoneImperiale.CITE || ici == ZoneImperiale.AUCUNE || zone == ZoneImperiale.AUCUNE
                   || ++attente >= (zone == ZoneImperiale.CITE ? DELAI_CITE : DELAI_DOMAINE))
        {
            zone = ici;
            attente = 0;
        }
        return zone;
    }

    private static ZoneImperiale position(@Nullable final CityZone cite, final String dimension, final double x, final double z, final int exclusion,
      final ZoneImperiale avant)
    {
        if (cite == null || !cite.dimension().equals(dimension))
        {
            return ZoneImperiale.AUCUNE;
        }
        if (cite.contains(dimension, x, z, avant == ZoneImperiale.CITE))
        {
            return ZoneImperiale.CITE;
        }
        if (exclusion <= 0)
        {
            return ZoneImperiale.VASTE_MONDE;
        }
        final double d = cite.distance(x, z);
        final boolean dedans = avant == ZoneImperiale.DOMAINE ? d <= exclusion + MARGE_DOMAINE : d < exclusion;
        return dedans ? ZoneImperiale.DOMAINE : ZoneImperiale.VASTE_MONDE;
    }

    public ZoneImperiale zone()
    {
        return zone;
    }

    /**
     * Back to the start (leaving a world): the next look counts at once.
     */
    public void reset()
    {
        zone = ZoneImperiale.AUCUNE;
        vu = false;
        attente = 0;
    }
}
