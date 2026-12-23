package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * Whether the player is stuck (conception tuto-refonte 3, « Secours »): then the help goes up a step, without reproach.
 * The rules are pure ({@link #cale}); the clock is kept here, per screen and in the world.
 * <ul>
 * <li>catalogue open 12 s without choosing a starred card, or 3 categories tried;</li>
 * <li>build mode 15 s without anything set down;</li>
 * <li>in the world, 40 s without opening the wand nor any progress while something is to be built.</li>
 * </ul>
 * Any progress of the state (a task done, a count up) starts the clocks again.
 */
public final class Secours
{
    public static final long CATALOGUE_MS = 12_000;
    public static final int  CATEGORIES   = 3;
    public static final long POSE_MS      = 15_000;
    public static final long MONDE_MS     = 40_000;
    /** Any other screen with a tip: after this long the tip may say more. */
    public static final long ECRAN_MS     = 20_000;

    public enum Ecran
    {
        CATALOGUE, CONSTRUCTION, AUTRE
    }

    private static WeakReference<Screen> screen = new WeakReference<>(null);
    private static long screenSince;
    private static long worldSince;
    @Nullable
    private static Parcours.Etat lastEtat;

    private Secours()
    {
    }

    /**
     * Whether the player is stuck on this screen.
     *
     * @param depuis         ms spent on the screen since it opened or since the last progress
     * @param categories     categories tried in the catalogue
     * @param choixEtoile    a starred card is selected in the catalogue
     * @param pose           the ghost is set down in the build mode
     */
    public static boolean cale(final Ecran ecran, final long depuis, final int categories, final boolean choixEtoile, final boolean pose)
    {
        return switch (ecran)
        {
            case CATALOGUE -> !choixEtoile && (depuis >= CATALOGUE_MS || categories >= CATEGORIES);
            case CONSTRUCTION -> !pose && depuis >= POSE_MS;
            case AUTRE -> depuis >= ECRAN_MS;
        };
    }

    /**
     * Whether the player is stuck in the world: something to build, and neither the wand opened nor any progress for 40 s.
     */
    public static boolean caleMonde(final boolean aBatir, final long depuis)
    {
        return aBatir && depuis >= MONDE_MS;
    }

    // --- Clocks ---

    /**
     * Called each frame a screen is drawn: restarts the screen's clock for a new screen or a progress.
     */
    static void ecran(final Screen now, final Parcours.Etat etat)
    {
        final long t = Util.getMillis();
        if (screen.get() != now)
        {
            screen = new WeakReference<>(now);
            screenSince = t;
        }
        if (progres(etat))
        {
            screenSince = t;
        }
        // A screen open is not idling in the world
        worldSince = t;
    }

    /**
     * Called each HUD frame without screen.
     */
    static void monde(final Parcours.Etat etat)
    {
        // The first frame in the world starts the clock: a player who just logged in is not stuck yet
        if (progres(etat) || worldSince == 0)
        {
            worldSince = Util.getMillis();
        }
        screen = new WeakReference<>(null);
    }

    /**
     * Something the player did that counts as trying (a click in the catalogue on a starred card): the screen's clock
     * starts again.
     */
    static void essai()
    {
        screenSince = Util.getMillis();
    }

    static long depuisEcran()
    {
        return Util.getMillis() - screenSince;
    }

    static long depuisMonde()
    {
        return Util.getMillis() - worldSince;
    }

    private static boolean progres(final Parcours.Etat etat)
    {
        final boolean moved = lastEtat != null && !lastEtat.equals(etat);
        lastEtat = etat;
        return moved;
    }
}
