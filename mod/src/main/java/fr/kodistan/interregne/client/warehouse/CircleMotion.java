package fr.kodistan.interregne.client.warehouse;

/**
 * The curves of the magic circles, as pure functions so they can be tested and tuned apart from the drawing. Every one of
 * them starts and ends at rest: nothing snaps.
 */
final class CircleMotion
{
    /** Ticks a circle takes to open, and to close. */
    static final int OPEN_TICKS = 16;
    static final int CLOSE_TICKS = 20;
    /** The goods leave the roof this long after their circle starts to open. */
    static final int LEAD_TICKS = 10;
    /** A circle stays open this long after its last goods, in case more come. */
    static final int LINGER_TICKS = 14;
    /** Ticks between two items of the same transfer. */
    static final int GAP_TICKS = 6;
    /** How long an item takes to be drawn up, and to float down. */
    static final int UP_TICKS = 44;
    static final int DOWN_TICKS = 54;
    /** The arrival opens this long after the departure: the eye has seen the first goods vanish before they come out. */
    static final int ARRIVAL_DELAY_TICKS = 40;

    private CircleMotion()
    {
    }

    static float clamp(final float t)
    {
        return t < 0 ? 0 : Math.min(t, 1);
    }

    static float smooth(final float t)
    {
        final float c = clamp(t);
        return c * c * (3 - 2 * c);
    }

    static float smoother(final float t)
    {
        final float c = clamp(t);
        return c * c * c * (c * (c * 6 - 15) + 10);
    }

    /**
     * Size of a circle, 0 to 1, for how far it is open: it goes a little past its size and settles; closing, it swells a
     * little before it shrinks.
     */
    static float size(final float open)
    {
        final float t = clamp(open) - 1;
        final float back = 1.25f;
        return Math.max(0, 1 + (back + 1) * t * t * t + back * t * t);
    }

    /**
     * Height of an item between the roof (0) and the circle (1). Up: lifted gently, it hangs a moment, then is sucked in.
     */
    static float height(final float t, final boolean up)
    {
        final float c = clamp(t);
        if (up)
        {
            return 0.6f * smooth(c / 0.8f) + 0.4f * c * c * c * c;
        }
        // Down: out of the circle without a jolt, a long even float, a soft landing
        return 1 - (0.5f * smooth(c) + 0.5f * smoother(c));
    }

    /** Distance of an item from the axis, as a share of its widest turn: 0 on the roof and in the heart of the circle. */
    static float spread(final float t, final boolean up)
    {
        final float c = clamp(t);
        return (float) Math.sin(Math.PI * (up ? Math.pow(c, 1.2) : Math.pow(c, 0.8)));
    }

    /** Turns made around the axis: faster and faster on the way up, slower and slower on the way down. */
    static float turns(final float t, final boolean up)
    {
        final float c = clamp(t);
        return up ? 0.7f * c + 0.9f * c * c * c : 1.2f * c - 0.4f * c * c;
    }

    /** Size of an item: it grows out of one end and shrinks into the other. */
    static float scale(final float t, final boolean up)
    {
        return up ? smooth(t / 0.2f) * smooth((1 - t) / 0.16f) : smooth(t / 0.16f) * smooth((1 - t) / 0.14f);
    }
}
