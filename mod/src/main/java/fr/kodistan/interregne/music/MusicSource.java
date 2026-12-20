package fr.kodistan.interregne.music;

/**
 * Who decides the music at a given moment, from the strongest to the weakest.
 */
public enum MusicSource
{
    /**
     * A mini-game in progress (the archery range...): its track, looped, over everything else, the city included.
     */
    MINIGAME("Mini-jeu"),
    /**
     * Inside a PvP arena: its own pool, over the city and the colonies.
     */
    ARENE("Arène"),
    /**
     * The imperial city: one theme, looped, over everything else.
     */
    CITY("Cité impériale"),
    /**
     * Around the city, where no town may be founded: one theme, looped.
     */
    DOMAINE("Domaine impérial"),
    /**
     * Inside a colony's zone: its own pool.
     */
    COLONY("Colonie"),
    /**
     * Anywhere else: Minecraft's own choice, with the creative tracks added to it.
     */
    SURVIVAL("Survie");

    private final String label;

    MusicSource(final String label)
    {
        this.label = label;
    }

    public String label()
    {
        return label;
    }
}
