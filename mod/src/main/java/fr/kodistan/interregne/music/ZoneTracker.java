package fr.kodistan.interregne.music;

import org.jetbrains.annotations.Nullable;

/**
 * Decides, tick after tick, who owns the music: the imperial city, a colony or the normal survival music. Pure logic,
 * no Minecraft in it, so the priorities can be tested without a client.
 * <p>
 * Priorities, strongest first: mini-game, arena, city, colony, survival. A source without any track to play never wins: a world whose
 * city has no theme file yet falls back to the colony pool, then to survival.
 */
public final class ZoneTracker
{
    /**
     * After leaving a zone, the normal music waits this long (10 s) before it starts again: the zone's track is
     * still fading out, and a silence between two moods is better than a cut.
     */
    public static final int RELEASE_HOLD_TICKS = 200;

    private boolean inCity;
    private MusicSource source = MusicSource.SURVIVAL;
    private int hold;

    /**
     * One tick of the decision.
     *
     * @param city        the city's zone, null when the world has none
     * @param dimension   the dimension the player is in
     * @param inColony    whether the player stands in a colony's zone
     * @param cityReady   whether the city has a theme to play
     * @param colonyReady whether the colony pool has a track to play
     * @return who owns the music now
     */
    public MusicSource update(@Nullable final CityZone city, final String dimension, final double x, final double z,
                              final boolean inColony, final boolean cityReady, final boolean colonyReady)
    {
        return update(city, dimension, x, z, inColony, cityReady, colonyReady, false, false, false);
    }

    /**
     * One tick of the decision, mini-game and arena included.
     *
     * @param minigame   whether a mini-game is in progress and has a track to play: it wins over everything
     * @param inArena    whether the player is in an arena dimension
     * @param arenaReady whether the arena pool has a track to play (empty until the music pack has one)
     */
    public MusicSource update(@Nullable final CityZone city, final String dimension, final double x, final double z,
                              final boolean inColony, final boolean cityReady, final boolean colonyReady, final boolean minigame,
                              final boolean inArena, final boolean arenaReady)
    {
        inCity = city != null && city.contains(dimension, x, z, inCity);
        final MusicSource next;
        if (minigame)
        {
            next = MusicSource.MINIGAME;
        }
        else if (inArena && arenaReady)
        {
            next = MusicSource.ARENE;
        }
        else if (inCity && cityReady)
        {
            next = MusicSource.CITY;
        }
        else if (inColony && colonyReady)
        {
            next = MusicSource.COLONY;
        }
        else
        {
            next = MusicSource.SURVIVAL;
        }
        if (next == MusicSource.SURVIVAL && source != MusicSource.SURVIVAL)
        {
            hold = RELEASE_HOLD_TICKS;
        }
        else if (next != MusicSource.SURVIVAL)
        {
            hold = 0;
        }
        else if (hold > 0)
        {
            hold--;
        }
        source = next;
        return source;
    }

    public MusicSource source()
    {
        return source;
    }

    /**
     * Whether Minecraft's own music must stay quiet: a zone owns the music, or just let go of it.
     */
    public boolean silencesVanilla()
    {
        return source != MusicSource.SURVIVAL || hold > 0;
    }

    public boolean inCity()
    {
        return inCity;
    }

    public int holdLeft()
    {
        return hold;
    }

    /**
     * Back to the start (leaving a world).
     */
    public void reset()
    {
        inCity = false;
        source = MusicSource.SURVIVAL;
        hold = 0;
    }
}
