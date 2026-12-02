package fr.kodistan.interregne.client.hut.filons;

/**
 * Aiming like in Valorant, free of Minecraft so the unit tests can check it. The scene is a fixed wall seen through a
 * 103° horizontal field of view (Valorant's), drawn with a perspective projection in the prototype's 320 × 180 frame; the
 * crosshair turns over it by yaw and pitch, 0.07° per mouse count times the Valorant sensitivity. A flick to a target
 * thus takes the same mouse distance as in Valorant. Targets have a size in degrees, and a hit is an angle.
 * <p>
 * Angles in degrees; pitch grows downwards, like the screen's y.
 */
public final class FilonsAim
{
    /**
     * Valorant's yaw (and pitch) per mouse count at sensitivity 1.
     */
    public static final double DEGREES_PER_COUNT = 0.07;

    /**
     * Valorant's horizontal field of view, whatever the screen.
     */
    public static final double FOV = 103;

    public static final double WIDTH = 320;
    public static final double HEIGHT = 180;

    private static final double TAN_H = Math.tan(Math.toRadians(FOV / 2));
    private static final double TAN_V = TAN_H * HEIGHT / WIDTH;

    /**
     * NOT VALIDATED, from the prototype: a nugget is 9 pixels across 320 at the centre (about 4°), and a click counts within
     * 11 pixels (about 4.9°).
     */
    public static final double TARGET_DEGREES = Math.toDegrees(Math.atan(9 * TAN_H / (WIDTH / 2)));
    public static final double HIT_DEGREES = Math.toDegrees(Math.atan(11 * TAN_H / (WIDTH / 2)));

    private FilonsAim()
    {
    }

    /**
     * Where a direction shows in the scene: {x, y} in the 320 × 180 frame.
     */
    public static double[] project(final double yaw, final double pitch)
    {
        final double y = Math.toRadians(yaw);
        final double p = Math.toRadians(pitch);
        final double dx = Math.cos(p) * Math.sin(y);
        final double dy = Math.sin(p);
        final double dz = Math.cos(p) * Math.cos(y);
        return new double[] {WIDTH / 2 + dx / dz / TAN_H * WIDTH / 2, HEIGHT / 2 + dy / dz / TAN_V * HEIGHT / 2};
    }

    /**
     * The direction {yaw, pitch} seen at this point of the scene.
     */
    public static double[] unproject(final double x, final double y)
    {
        final double tx = (x - WIDTH / 2) / (WIDTH / 2) * TAN_H;
        final double ty = (y - HEIGHT / 2) / (HEIGHT / 2) * TAN_V;
        return new double[] {Math.toDegrees(Math.atan(tx)), Math.toDegrees(Math.atan2(ty, Math.sqrt(1 + tx * tx)))};
    }

    /**
     * The angle between two directions, degrees.
     */
    public static double angle(final double yaw1, final double pitch1, final double yaw2, final double pitch2)
    {
        final double[] a = unit(yaw1, pitch1);
        final double[] b = unit(yaw2, pitch2);
        final double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot))));
    }

    private static double[] unit(final double yaw, final double pitch)
    {
        final double y = Math.toRadians(yaw);
        final double p = Math.toRadians(pitch);
        return new double[] {Math.cos(p) * Math.sin(y), Math.sin(p), Math.cos(p) * Math.cos(y)};
    }

    /**
     * Degrees turned per mouse count at this Valorant sensitivity. The mouse's DPI is not in it: the counts the mouse sends
     * already carry it, as in Valorant.
     */
    public static double degreesPerCount(final double sensitivity)
    {
        return DEGREES_PER_COUNT * sensitivity;
    }

    /**
     * Valorant's eDPI (sensitivity × DPI), the figure players compare.
     */
    public static double edpi(final double sensitivity, final int dpi)
    {
        return sensitivity * dpi;
    }

    /**
     * Centimetres of mouse travel for a full turn.
     */
    public static double cmPer360(final double sensitivity, final int dpi)
    {
        return sensitivity <= 0 || dpi <= 0 ? 0 : 360 / degreesPerCount(sensitivity) / dpi * 2.54;
    }

    /**
     * The crosshair after the mouse moved by these counts, kept inside the scene: {yaw, pitch}.
     */
    public static double[] turn(final double yaw, final double pitch, final double countsX, final double countsY, final double sensitivity)
    {
        final double k = degreesPerCount(sensitivity);
        final double half = FOV / 2;
        final double newYaw = Math.max(-half, Math.min(half, yaw + countsX * k));
        // Within the top and bottom edges at this yaw
        final double limit = Math.toDegrees(Math.atan(TAN_V * Math.cos(Math.toRadians(newYaw))));
        final double newPitch = Math.max(-limit, Math.min(limit, pitch + countsY * k));
        return new double[] {newYaw, newPitch};
    }

    /**
     * How big, in scene pixels, a target of {@link #TARGET_DEGREES} shows at this direction: bigger towards the edges, as
     * a wide field of view stretches them.
     */
    public static double radius(final double yaw, final double pitch)
    {
        final double[] centre = project(yaw, pitch);
        final double[] right = project(yaw + TARGET_DEGREES, pitch);
        final double[] down = project(yaw, pitch + TARGET_DEGREES);
        return (Math.abs(right[0] - centre[0]) + Math.abs(down[1] - centre[1])) / 2;
    }
}
