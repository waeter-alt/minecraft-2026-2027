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

    /**
     * Into the palace: the old track is gone in a quarter of a second…
     */
    public static final int COUPE_PALAIS_TICKS = 5;
    /**
     * …and the palace's theme is at full volume a tenth of a second after it starts.
     */
    public static final int ENTREE_PALAIS_TICKS = 2;

    public static Passage entre(final MusicSource de, final MusicSource vers)
    {
        if (vers == MusicSource.MINIGAME)
        {
            // A mini-game's track starts with the game: what it replaces makes room fast, still with a fade
            return new Passage(Voice.YIELD_TICKS, Fade.IN_TICKS, false);
        }
        if (vers == MusicSource.PALAIS)
        {
            // Duncan, 2026-12-22: the top of the stair is where the Empire's grandeur hits, so what played before is cut
            // and the palace's theme comes in at once, no fade worth hearing
            return new Passage(COUPE_PALAIS_TICKS, ENTREE_PALAIS_TICKS, false);
        }
        if (de == MusicSource.PALAIS && vers == MusicSource.CITY)
        {
            // Walking back down into the city: the two themes cross over like the city's and the domain's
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
