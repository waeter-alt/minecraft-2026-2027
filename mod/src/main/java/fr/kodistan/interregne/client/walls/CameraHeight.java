package fr.kodistan.interregne.client.walls;

/**
 * Height rules of an aerial camera, free of any Minecraft class so they can be tested alone: the point looked at rides
 * the highest ground around it rather than the ground right under it, rises quickly and sinks slowly, and the camera
 * itself never goes below a floor above the highest ground near it.
 */
public final class CameraHeight
{
    /**
     * Height of one ground column, or NONE where nothing is known (chunk not loaded).
     */
    @FunctionalInterface
    public interface Ground
    {
        int at(int x, int z);
    }

    public static final int NONE = Integer.MIN_VALUE;

    /**
     * Ground sampled around the looked-at point: a cliff or a hole a few blocks away must not move the view.
     */
    public static final int FOCUS_RADIUS = 6;
    public static final int FOCUS_STEP = 2;
    /**
     * Ground sampled around the camera itself, and the least height it keeps above the highest of it.
     */
    public static final int CAMERA_RADIUS = 3;
    public static final int CAMERA_STEP = 3;
    public static final double CAMERA_CLEARANCE = 8;

    /**
     * Rates (1/s) of the exponential easing: up is quick so nothing ever hides behind a rising slope, down is slow so a
     * ravine crossed in a second does not make the view drop.
     */
    public static final double RISE = 8;
    public static final double FALL = 1.2;
    /**
     * Fastest the view may sink, in blocks per second: the easing alone would drop a deep valley's whole height at once.
     */
    public static final double MAX_FALL = 6;

    private CameraHeight()
    {
    }

    /**
     * The highest ground in the square of the given radius around (x, z), sampled every step blocks (edges included),
     * or NONE when no column of it is loaded. Unloaded columns do not count as low ground.
     */
    public static int highestAround(final Ground ground, final int x, final int z, final int radius, final int step)
    {
        int best = NONE;
        for (int dx = -radius; dx <= radius; dx += step)
        {
            for (int dz = -radius; dz <= radius; dz += step)
            {
                best = Math.max(best, ground.at(x + dx, z + dz));
            }
        }
        return best;
    }

    /**
     * Eases current toward target, quickly upward, slowly (and at most MAX_FALL per second) downward. NaN current (first use) takes the target at
     * once; NONE target (nothing known) keeps current.
     */
    public static double follow(final double current, final double target, final double seconds)
    {
        if (target == NONE)
        {
            return current;
        }
        if (Double.isNaN(current))
        {
            return target;
        }
        final double time = Math.max(0, seconds);
        if (target > current)
        {
            return current + (target - current) * (1 - Math.exp(-RISE * time));
        }
        return current + Math.max((target - current) * (1 - Math.exp(-FALL * time)), -MAX_FALL * time);
    }

    /**
     * Height the point looked at should ease toward: standing on the highest ground around it.
     */
    public static double focusTarget(final Ground ground, final double x, final double z)
    {
        final int top = highestAround(ground, (int) Math.floor(x), (int) Math.floor(z), FOCUS_RADIUS, FOCUS_STEP);
        return top == NONE ? NONE : top + 1;
    }

    /**
     * Height the camera must not go under at (x, z): clearance above the highest ground near it.
     */
    public static double cameraFloorTarget(final Ground ground, final double x, final double z)
    {
        final int top = highestAround(ground, (int) Math.floor(x), (int) Math.floor(z), CAMERA_RADIUS, CAMERA_STEP);
        return top == NONE ? NONE : top + CAMERA_CLEARANCE;
    }

    /**
     * The camera's height: the one the view asks for, lifted to the floor when the floor is known and higher.
     */
    public static double cameraY(final double wanted, final double floor)
    {
        return Double.isNaN(floor) ? wanted : Math.max(wanted, floor);
    }
}
