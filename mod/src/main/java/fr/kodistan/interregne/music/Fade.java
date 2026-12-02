package fr.kodistan.interregne.music;

/**
 * The volume ramp of a zone's track: up when it starts, down when the player leaves.
 */
public final class Fade
{
    /**
     * Ticks to go from silence to full volume (2 s).
     */
    public static final int IN_TICKS = 40;
    /**
     * Ticks to go from full volume to silence (3 s).
     */
    public static final int OUT_TICKS = 60;
    /**
     * Never exactly silent when starting: a sound whose volume is zero is skipped by the sound engine.
     */
    public static final float FLOOR = 0.01F;

    private Fade()
    {
    }

    /**
     * One tick later.
     *
     * @param level the current level, 0 to 1
     * @return the next level, 0 to 1
     */
    public static float step(final float level, final boolean fadingOut)
    {
        if (fadingOut)
        {
            return Math.max(0F, level - 1F / OUT_TICKS);
        }
        return Math.min(1F, level + 1F / IN_TICKS);
    }
}
