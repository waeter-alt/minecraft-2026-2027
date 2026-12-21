package fr.kodistan.interregne.music;

/**
 * How the music goes from one source to the next: how long the old track takes to leave, the new one to come in, and
 * whether the two overlap at constant power or the new one waits for silence.
 *
 * @param sortie ticks for the old track to fade out
 * @param entree ticks for the new track to fade in
 * @param croise true for a crossfade between the two
 */
public record Passage(int sortie, int entree, boolean croise)
{
    /**
     * Between the city and its domain (4 s).
     */
    public static final int CROISE_TICKS = 80;
    /**
     * Into the domain from the wide world (6 s), Minecraft's music leaving at the same pace.
     */
    public static final int ENTREE_DOMAINE_TICKS = 120;
    /**
     * Out of the domain into the wide world (8 s): over before Minecraft's music may come back
     * ({@link ZoneTracker#RELEASE_HOLD_TICKS}).
     */
    public static final int SORTIE_DOMAINE_TICKS = 160;

    public static Passage entre(final MusicSource de, final MusicSource vers)
    {
        if (vers == MusicSource.MINIGAME)
        {
            // A mini-game's track starts with the game: what it replaces makes room fast, still with a fade
            return new Passage(Voice.YIELD_TICKS, Fade.IN_TICKS, false);
        }
        // The palace is the city's heart: its theme and the city's cross over like the city's and the domain's
        if ((de == MusicSource.CITY && vers == MusicSource.PALAIS) || (de == MusicSource.PALAIS && vers == MusicSource.CITY))
        {
            return new Passage(CROISE_TICKS, CROISE_TICKS, true);
        }
        if ((de == MusicSource.CITY && vers == MusicSource.DOMAINE) || (de == MusicSource.DOMAINE && vers == MusicSource.CITY))
        {
            return new Passage(CROISE_TICKS, CROISE_TICKS, true);
        }
        if (de == MusicSource.DOMAINE && vers == MusicSource.SURVIVAL)
        {
            return new Passage(SORTIE_DOMAINE_TICKS, Fade.IN_TICKS, false);
        }
        if (de == MusicSource.SURVIVAL && vers == MusicSource.DOMAINE)
        {
            return new Passage(Fade.OUT_TICKS, ENTREE_DOMAINE_TICKS, true);
        }
        return new Passage(Fade.OUT_TICKS, Fade.IN_TICKS, false);
    }
}
