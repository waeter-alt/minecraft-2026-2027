package fr.kodistan.interregne.client.arena.parts;

/**
 * The bat's charge gauge (demande de Duncan du 2026-12-12), its numbers only, so JUnit can check them: a small upright
 * bar beside the crosshair that fills from the bottom, white, then yellow, then red and shaking once full. In GUI
 * units, like the crosshair: it follows the GUI scale.
 */
public final class BatGauge
{
    /** Outer size, frame included, and gap from the crosshair's middle (right of the bat's circle, radius 11-12). */
    public static final int WIDTH = 4;
    public static final int HEIGHT = 18;
    public static final int GAP = 16;
    /** From this charge on, the fill is yellow; at full charge, red. */
    public static final double YELLOW_FROM = 0.5;
    public static final int WHITE = 0xFFF2F2F2;
    public static final int YELLOW = 0xFFFFD23F;
    public static final int RED = 0xFFFF3B30;
    public static final int FRAME = 0xC0000000;
    public static final int BACK = 0x80303030;
    /** How far it shakes once full, in GUI pixels. */
    public static final int SHAKE = 1;

    private BatGauge()
    {
    }

    public static int color(final double charge)
    {
        if (charge >= 1)
        {
            return RED;
        }
        return charge >= YELLOW_FROM ? YELLOW : WHITE;
    }

    /** Pixels filled inside the frame, from 0 to {@code HEIGHT - 2}. */
    public static int filled(final double charge)
    {
        final int inner = HEIGHT - 2;
        return (int) Math.round(Math.max(0, Math.min(1, charge)) * inner);
    }

    public static boolean shakes(final double charge)
    {
        return charge >= 1;
    }
}
