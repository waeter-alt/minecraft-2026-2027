package fr.kodistan.interregne.client.dev;

import net.minecraft.Util;

/**
 * The game's clock for {@link JoueurDirect}: real time minus every pause between two orders. Installed as
 * {@code Util.timeSource}, so whatever counts with {@code Util.getMillis()} / {@code Util.getNanos()} stops while the
 * agent thinks: the client's ticks (its DeltaTracker), the integrated server's ticks, tooltips, double-click delays,
 * and the mod's own HUD and tutorial timers. Frames still render, on a frozen game.
 * <p>
 * One immutable state read in one go, so a reader never mixes an old freeze instant with a new offset (time would step back).
 */
public final class JoueurHorloge
{
    private record Etat(long figeeA, long decalage)
    {
    }

    private static volatile Etat etat = new Etat(-1, 0);
    private static boolean installee;

    private JoueurHorloge()
    {
    }

    static void installer()
    {
        if (!installee)
        {
            installee = true;
            Util.timeSource = JoueurHorloge::nanos;
        }
    }

    public static long nanos()
    {
        final Etat e = etat;
        return (e.figeeA() >= 0 ? e.figeeA() : System.nanoTime()) - e.decalage();
    }

    public static long millis()
    {
        return nanos() / 1_000_000L;
    }

    static synchronized void figer()
    {
        if (etat.figeeA() < 0)
        {
            etat = new Etat(System.nanoTime(), etat.decalage());
        }
    }

    static synchronized void reprendre()
    {
        final Etat e = etat;
        if (e.figeeA() >= 0)
        {
            etat = new Etat(-1, e.decalage() + System.nanoTime() - e.figeeA());
        }
    }

    public static boolean figee()
    {
        return etat.figeeA() >= 0;
    }
}
