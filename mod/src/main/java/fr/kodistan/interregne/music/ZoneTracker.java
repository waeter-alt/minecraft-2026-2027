package fr.kodistan.interregne.music;

import fr.kodistan.interregne.zone.DetecteurPalais;
import fr.kodistan.interregne.zone.DetecteurZone;
import fr.kodistan.interregne.zone.ZoneImperiale;
import org.jetbrains.annotations.Nullable;

/**
 * Decides, tick after tick, who owns the music: the imperial city, its domain, a colony or the normal survival music. Pure logic,
 * no Minecraft in it, so the priorities can be tested without a client.
 * <p>
 * Priorities, strongest first: mini-game, arena, dungeon, palace, city, domain, colony, survival. A source without any track to play never wins: a world whose
 * city has no theme file yet falls back to the colony pool, then to survival.
 */
public final class ZoneTracker
{
    /**
     * After leaving a zone, the normal music waits this long (10 s) before it starts again: the zone's track is
     * still fading out, and a silence between two moods is better than a cut.
     */
    public static final int RELEASE_HOLD_TICKS = 200;

    private final DetecteurZone zones = new DetecteurZone();
    private final DetecteurPalais palais = new DetecteurPalais();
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
        return update(city, dimension, x, z, inColony, cityReady, colonyReady, false, false, false, 0, false);
    }

    /**
     * One tick of the decision, in a world without an imperial domain.
     */
    public MusicSource update(@Nullable final CityZone city, final String dimension, final double x, final double z,
                              final boolean inColony, final boolean cityReady, final boolean colonyReady, final boolean minigame,
                              final boolean inArena, final boolean arenaReady)
    {
        return update(city, dimension, x, z, inColony, cityReady, colonyReady, minigame, inArena, arenaReady, 0, false);
    }

    /**
     * One tick of the decision, everything included.
     *
     * @param minigame   whether a mini-game is in progress and has a track to play: it wins over everything
     * @param inArena    whether the player is in an arena dimension
     * @param arenaReady whether the arena pool has a track to play (empty until the music pack has one)
     * @param exclusion  depth of the imperial domain around the city, in blocks, 0 for none
     * @param domainReady whether the domain has a theme to play
     */
    public MusicSource update(@Nullable final CityZone city, final String dimension, final double x, final double z,
                              final boolean inColony, final boolean cityReady, final boolean colonyReady, final boolean minigame,
                              final boolean inArena, final boolean arenaReady, final int exclusion, final boolean domainReady)
    {
        return update(city, dimension, x, z, inColony, cityReady, colonyReady, minigame, inArena, arenaReady, exclusion, domainReady, 0, false, false);
    }

    /**
     * One tick of the decision, dungeons and palace included.
     *
     * @param dungeon      the dungeon the player is in (1 to 3), 0 outside the dungeons
     * @param dungeonReady whether that dungeon has a theme to play
     * @param palaceReady  whether the palace has a theme to play
     */
    public MusicSource update(@Nullable final CityZone city, final String dimension, final double x, final double z,
                              final boolean inColony, final boolean cityReady, final boolean colonyReady, final boolean minigame,
                              final boolean inArena, final boolean arenaReady, final int exclusion, final boolean domainReady,
                              final int dungeon, final boolean dungeonReady, final boolean palaceReady)
    {
        // A town founded at the domain's limit spreads into it: its land is the town's, not the Empire's
        final ZoneImperiale zone = zones.update(city, dimension, x, z, inColony ? 0 : exclusion);
        final boolean inPalace = palais.update(city, dimension, x, z);
        final MusicSource next;
        if (minigame)
        {
            next = MusicSource.MINIGAME;
        }
        else if (inArena && arenaReady)
        {
            next = MusicSource.ARENE;
        }
        else if (dungeon >= 1 && dungeon <= 3 && dungeonReady)
        {
            next = MusicSource.values()[MusicSource.DONJON_1.ordinal() + dungeon - 1];
        }
        else if (inPalace && palaceReady)
        {
            next = MusicSource.PALAIS;
        }
        else if (zone == ZoneImperiale.CITE && cityReady)
        {
            next = MusicSource.CITY;
        }
        else if (zone == ZoneImperiale.DOMAINE && domainReady)
        {
            next = MusicSource.DOMAINE;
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

    /**
     * Whether the player is in the imperial palace (platform, and great stair from its middle up), whatever the music: the
     * palace's zone panel reads this.
     */
    public boolean inPalace()
    {
        return palais.dedans();
    }

    public boolean inCity()
    {
        return zones.zone() == ZoneImperiale.CITE;
    }

    public ZoneImperiale zone()
    {
        return zones.zone();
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
        zones.reset();
        palais.reset();
        source = MusicSource.SURVIVAL;
        hold = 0;
    }
}
