package fr.kodistan.interregne.client.arena;

import java.util.function.IntToDoubleFunction;

/**
 * How a capture zone looks, without anything of Minecraft (retours 3, critère 5): its state as this player sees it, its
 * colour and blink, how much of the ring a progress fills, whether the camera stands in it, and where its floor is.
 */
public final class ZoneStyle
{
    /** One colour for one meaning: the circle on the ground, the panel and the marker share it. */
    public enum State
    {
        /** It moved and opens here in a few seconds: faint. */
        WAITING(0xD8D2C0, 0.45F),
        FREE(0xFFC940, 1F),
        MINE(0x6FE05A, 1F),
        ENEMY(0xFF5A48, 1F),
        CONTESTED(0xFF9A2E, 1F);

        private final int rgb;
        private final float strength;

        State(final int rgb, final float strength)
        {
            this.rgb = rgb;
            this.strength = strength;
        }

        public int rgb()
        {
            return rgb;
        }

        /** A factor on every opacity of the zone. */
        float strength()
        {
            return strength;
        }
    }

    /** A contested zone lights up and fades this often. */
    static final long BLINK_MILLIS = 250;
    private static final float BLINK_LOW = 0.3F;

    private ZoneStyle()
    {
    }

    /**
     * @param waiting   it is not open yet at this place
     * @param contested two sides stand in it
     * @param held      a side holds the bar
     * @param own       that side is this player's
     */
    static State state(final boolean waiting, final boolean contested, final boolean held, final boolean own)
    {
        if (waiting)
        {
            return State.WAITING;
        }
        if (contested)
        {
            return State.CONTESTED;
        }
        if (!held)
        {
            return State.FREE;
        }
        return own ? State.MINE : State.ENEMY;
    }

    /** The opacity of the zone at this moment: only a contested one blinks. */
    static float alpha(final State state, final long millis)
    {
        if (state == State.CONTESTED && millis / BLINK_MILLIS % 2 != 0)
        {
            return BLINK_LOW;
        }
        return state.strength();
    }

    static int argb(final int rgb, final float alpha)
    {
        return Math.round(Math.max(0F, Math.min(1F, alpha)) * 255F) << 24 | rgb & 0xFFFFFF;
    }

    /** The colour {@code part} of the way to white, to make a line stand out of its own colour. */
    static int whiten(final int rgb, final float part)
    {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
        {
            final int c = rgb >> shift & 0xFF;
            out |= Math.round(c + (255 - c) * part) << shift;
        }
        return out;
    }

    /** How many of the ring's segments a progress of 0 to 1 fills; a capture just begun already shows one. */
    static int filled(final float progress, final int segments)
    {
        if (progress <= 0F)
        {
            return 0;
        }
        return Math.max(1, Math.min(segments, Math.round(progress * segments)));
    }

    /**
     * The bar shown, run towards the one received (the server sends one a second at most). It drops at once when the hill
     * is emptied or taken over.
     */
    static float towards(final float shown, final float target, final float seconds)
    {
        if (target <= 0F)
        {
            return 0F;
        }
        final float step = 0.3F * Math.max(0F, seconds);
        if (Math.abs(target - shown) <= step || Math.abs(target - shown) > 0.4F)
        {
            return target;
        }
        return shown + Math.signum(target - shown) * step;
    }

    /** Whether the point stands in the zone's cylinder, with the bounds the server counts (ArenaObjectives.inHill). */
    static boolean inside(final double x, final double y, final double z, final double centreX, final double baseY, final double centreZ,
      final double radius, final double height)
    {
        final double dx = x - centreX;
        final double dz = z - centreZ;
        return dx * dx + dz * dz <= radius * radius && y >= baseY - 1 && y <= baseY + height + 1;
    }

    /**
     * The floor of one column of a zone, to lay the tint on its relief: standing on the zone's level, the top of what
     * fills it (a step, a table), else the first floor under it.
     *
     * @param topAt for the block at a height, how high its solid top is above its bottom, 0 when nothing to stand on
     * @param base  the height of the zone's feet
     * @param up    how far above it a raised floor is followed
     * @param down  how far under it a floor is looked for
     * @return the floor's height, {@link Double#NaN} with none (a hole)
     */
    static double floor(final IntToDoubleFunction topAt, final int base, final int up, final int down)
    {
        if (topAt.applyAsDouble(base) > 0)
        {
            int y = base;
            while (y < base + up && topAt.applyAsDouble(y + 1) > 0)
            {
                y++;
            }
            return y + topAt.applyAsDouble(y);
        }
        for (int y = base - 1; y >= base - down; y--)
        {
            final double top = topAt.applyAsDouble(y);
            if (top > 0)
            {
                return y + top;
            }
        }
        return Double.NaN;
    }
}
