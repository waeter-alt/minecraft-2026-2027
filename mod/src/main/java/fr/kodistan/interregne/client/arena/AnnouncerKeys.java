package fr.kodistan.interregne.client.arena;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Which clip of the private announcer goes with which arena event (spec 6.2). Pure logic, no Minecraft in it.
 * <p>
 * {@code ./gradlew annonceusePrivee} turns each clip of {@code atelier/arenePVP/sorted/} into a variant of the sound
 * event {@code interregne:annonce.<key>}: the key is the ASCII name of the clip's folder, unless the table
 * {@code mod/env/annonceuse.json} names another one for that file (the sorting put some words in the wrong folder). The
 * client plays a key only when its event exists, so a key without a clip (today {@code entree_<arena>}) is a ready hook:
 * drop the recordings in a folder of that name, run the task again, and the voice plays, without any change here.
 * <p>
 * Never mapped: {@code ace}, the {@code bienvenue*} clips.
 */
public final class AnnouncerKeys
{
    /**
     * Prefix of the sound events written by {@code annonceusePrivee}.
     */
    public static final String EVENT_PREFIX = "annonce.";

    public static final String FIRST_BLOOD = "premier_sang";
    public static final String SHUTDOWN = "interruption";
    public static final String PENTA = "quintuple";
    public static final String PENTA_ENEMY = "quintuple_ennemi";
    public static final String SEXTUPLE = "sextuple";
    public static final String SEXTUPLE_ENEMY = "sextuple_ennemi";

    private static final String[][] MULTI = {
      {"doublee", "doublee_ennemie"},
      {"triplee", "triplee_ennemie"},
      {"quadruple", "quadruple_ennemi"},
      {PENTA, PENTA_ENEMY},
      {SEXTUPLE, SEXTUPLE_ENEMY},
    };

    // Index 0 is a streak of 3: no clip for the killer's side
    private static final String[][] STREAK = {
      {null, "meurtre_en_serie_ennemie"},
      {"carnage", "carnage_ennemi"},
      {"invincible", "un_ennemi_est_invincible"},
      {"domination", "un_ennemi_domine"},
      {"divin", "l_ennemi_est_un_dieu"},
      {"legendaire", "un_ennemi_est_legendaire"},
    };

    private AnnouncerKeys()
    {
    }

    /**
     * The key of a folder name: accents removed, lower case, anything but {@code a-z 0-9 _} turned into {@code _}
     * (Minecraft refuses them in resource names). {@code doublée} gives {@code doublee}.
     */
    public static String key(final String folder)
    {
        final String plain = Normalizer.normalize(folder, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    /**
     * The sound event path of a key, under the {@code interregne} namespace.
     */
    public static String event(final String key)
    {
        return EVENT_PREFIX + key;
    }

    /**
     * The clip of a kill: the multi-kill wins over the streak when both fall on the same kill (one voice at a time).
     *
     * @param multiKill 0, or 2 to 6 (double to sextuple; more counts as a sextuple)
     * @param streak    the killer's kills in a row after this kill
     * @param mine      whether the listener is the killer or in the killer's colony
     * @return the key, or null when this kill has no voice for this listener
     */
    public static String kill(final int multiKill, final int streak, final boolean mine)
    {
        if (multiKill >= 2)
        {
            return MULTI[Math.min(multiKill, 6) - 2][mine ? 0 : 1];
        }
        if (streak >= 3)
        {
            return STREAK[Math.min(streak, 8) - 3][mine ? 0 : 1];
        }
        return null;
    }

    /**
     * The same clip for everyone.
     */
    public static String firstBlood()
    {
        return FIRST_BLOOD;
    }

    /**
     * The same clip for everyone.
     */
    public static String shutdown()
    {
        return SHUTDOWN;
    }

    /**
     * Voice played on entering an arena: none today, the key is reserved for Duncan's recordings, one per arena
     * ({@code sorted/entree_portes/} for the arena {@code portes}).
     */
    public static String entry(final String arenaId)
    {
        return "entree_" + key(arenaId);
    }
}
