package fr.kodistan.interregne.music;

import org.jetbrains.annotations.Nullable;

/**
 * Who decides the music at a given moment, from the strongest to the weakest.
 */
public enum MusicSource
{
    /**
     * A mini-game in progress (the archery range...): its track, looped, over everything else, the city included.
     */
    MINIGAME("Mini-jeu", null),
    /**
     * Inside a PvP arena: its own pool, over the city and the colonies.
     */
    ARENE("Arène", null),
    /**
     * Inside one of the three dungeons: its theme, looped for as long as the player is in it. Over the arena's music as
     * over the city's (a dungeon is a dimension of its own, there is no city around it).
     */
    DONJON_1("Donjon 1", TrackPools.DUNGEON_1),
    DONJON_2("Donjon 2", TrackPools.DUNGEON_2),
    DONJON_3("Donjon 3", TrackPools.DUNGEON_3),
    /**
     * The imperial palace, in the city: its platform and the great stair from the middle up. One theme, looped, that
     * crosses over with the city's.
     */
    PALAIS("Palais impérial", TrackPools.PALACE),
    /**
     * The imperial city: one theme, looped, over everything else.
     */
    CITY("Cité impériale", TrackPools.CITY),
    /**
     * Around the city, where no town may be founded: one theme, looped.
     */
    DOMAINE("Domaine impérial", TrackPools.DOMAIN),
    /**
     * Inside a colony's zone: its own pool.
     */
    COLONY("Colonie", null),
    /**
     * Anywhere else: Minecraft's own choice, with the creative tracks added to it.
     */
    SURVIVAL("Survie", null);

    private final String label;
    private final String themePool;

    MusicSource(final String label, @Nullable final String themePool)
    {
        this.label = label;
        this.themePool = themePool;
    }

    /**
     * The pool of this source's single looped theme, null for a source that draws among several tracks (or none).
     */
    @Nullable
    public String themePool()
    {
        return themePool;
    }

    /**
     * Whether this source plays a theme of its own that resumes where it was left (the city's, the domain's, the palace's, a
     * dungeon's).
     */
    public boolean isTheme()
    {
        return themePool != null;
    }

    public String label()
    {
        return label;
    }
}
