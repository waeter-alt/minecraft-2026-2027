package fr.kodistan.interregne.music;

import java.util.Collection;

/**
 * The volume of one zone track, tick after tick, without Minecraft in it: it climbs with the fade in, falls with the fade
 * out, and waits in silence while another track is still fading out. Duncan's rule (2026-12-12): two of the mod's tracks
 * never play at the same time, and every handover is a fade, never a cut.
 */
public final class Voice
{
    /**
     * Fade out when a mini-game takes the music (1 s): its track starts with the game, so the one it replaces makes room
     * quickly, still with a fade.
     */
    public static final int YIELD_TICKS = 20;

    private float level;
    private boolean fadingOut;
    private boolean held;
    private int outTicks = Fade.OUT_TICKS;

    /**
     * @param waiting true when another track is still audible: this one starts silent and waits for it
     */
    public Voice(final boolean waiting)
    {
        held = waiting;
        level = waiting ? 0F : Fade.FLOOR;
    }

    /**
     * Whether a new track has to wait: some other track is still audible.
     */
    public static boolean mustWait(final Collection<Voice> others)
    {
        for (final Voice v : others)
        {
            if (v.level > 0F)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Holds the track silent, or lets it fade in once released.
     */
    public void hold(final boolean wait)
    {
        held = wait && !fadingOut;
    }

    /**
     * One tick later.
     */
    public void tick()
    {
        if (held)
        {
            level = 0F;
            return;
        }
        level = fadingOut ? Math.max(0F, level - 1F / outTicks) : Math.min(1F, level + 1F / Fade.IN_TICKS);
    }

    public void fadeOut(final int ticks)
    {
        fadingOut = true;
        held = false;
        outTicks = ticks;
    }

    public float level()
    {
        return level;
    }

    /**
     * The volume handed to the sound engine: silent while held, never exactly zero otherwise until the fade out is over
     * (a sound whose volume is zero at its start is skipped by the engine).
     */
    public float volume()
    {
        if (held)
        {
            return 0F;
        }
        return fadingOut ? level : Math.max(level, Fade.FLOOR);
    }

    public boolean held()
    {
        return held;
    }

    public boolean fadingOut()
    {
        return fadingOut;
    }

    /**
     * Faded out to silence: the track can be stopped.
     */
    public boolean gone()
    {
        return fadingOut && level <= 0F;
    }
}
