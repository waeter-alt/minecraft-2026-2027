package fr.kodistan.interregne.music;

import java.util.HashMap;
import java.util.Map;

/**
 * Remembers where each looped theme was when it was last heard, so a player who comes back soon finds it where he left it
 * instead of hearing its beginning again.
 */
public final class Reprise
{
    /**
     * How long a theme's place is kept (2 min); after that it starts over.
     */
    public static final int OUBLI_TICKS = 2400;

    private record Place(int position, long quand)
    {
    }

    private final Map<String, Place> places = new HashMap<>();

    /**
     * The track is heard now, {@code position} ticks after its beginning.
     */
    public void entendu(final String piste, final int position, final long maintenant)
    {
        places.put(piste, new Place(position, maintenant));
    }

    /**
     * Where to take the track up again, in ticks; 0 for its beginning.
     */
    public int position(final String piste, final long maintenant)
    {
        final Place place = places.get(piste);
        return place == null || maintenant - place.quand > OUBLI_TICKS ? 0 : place.position;
    }

    public void oublier()
    {
        places.clear();
    }
}
