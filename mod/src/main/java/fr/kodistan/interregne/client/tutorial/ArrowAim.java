package fr.kodistan.interregne.client.tutorial;

/**
 * Whether the tutorial's arrow aims at the hut block itself rather than above the roof (Duncan's point 6, capture 22):
 * inside the building, an arrow 4 blocks over the roof pointed at the ceiling. Pure, so {@code ArrowAimTest} covers it.
 */
public final class ArrowAim
{
    /** Close in the open: within this many blocks horizontally of the hut block… */
    static final double NEAR_HORIZONTAL = 10;
    /** …and this many vertically. */
    static final double NEAR_VERTICAL   = 6;
    /** Under a roof (the eye cannot see the sky): within this many blocks horizontally, whatever the height. */
    static final double ROOF_HORIZONTAL = 16;
    /** Close: the arrow's tip floats this high over the hut block's base, a fifth of a block over its top face. */
    public static final double NEAR_TIP = 1.2;
    /** Close: the arrow's fixed scale (3 blocks tall at 1), a small arrow turning just over the block. */
    public static final float NEAR_SCALE = 0.4f;

    /** Within this many blocks of the building's wall, the world arrow steps aside: the building is right there. */
    public static final double PROCHE = 6;
    /** The world arrow's height on screen, at most: a fifth of it. */
    static final double PART_ECRAN = 0.2;

    private ArrowAim()
    {
    }

    /**
     * The flat distance from a point to a box, 0 inside it.
     */
    public static double bord(final net.minecraft.world.phys.AABB box, final net.minecraft.world.phys.Vec3 at)
    {
        final double dx = Math.max(0, Math.max(box.minX - at.x, at.x - box.maxX));
        final double dz = Math.max(0, Math.max(box.minZ - at.z, at.z - box.maxZ));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * A distance as the tutorial says it: to the block under 20, to 5 beyond (it does not flicker while walking).
     */
    public static int arrondi(final double blocs)
    {
        return blocs < 20 ? (int) Math.round(blocs) : (int) (Math.round(blocs / 5) * 5);
    }

    /**
     * The largest scale at which an arrow {@code height} blocks tall, {@code distance} blocks away, stays within
     * {@link #PART_ECRAN} of a screen of this vertical field of view (degrees).
     */
    public static float plafond(final double distance, final double fov, final float height)
    {
        return (float) (PART_ECRAN * 2 * Math.max(0.5, distance) * Math.tan(Math.toRadians(fov / 2)) / height);
    }

    /**
     * @param dx        the hut block's centre minus the player's eye, east-west
     * @param dy        the same, up-down
     * @param dz        the same, north-south
     * @param underRoof the player's eye cannot see the sky
     * @return whether the arrow points at the hut block itself
     */
    public static boolean near(final double dx, final double dy, final double dz, final boolean underRoof)
    {
        final double horizontal = Math.sqrt(dx * dx + dz * dz);
        return horizontal <= NEAR_HORIZONTAL && Math.abs(dy) <= NEAR_VERTICAL || underRoof && horizontal <= ROOF_HORIZONTAL;
    }

    static String blocs(final int blocs)
    {
        return blocs + (blocs > 1 ? " blocs" : " bloc");
    }

    /** « Pont-levis · 0 bloc » said nothing: there, the name alone. */
    static String nomEtBlocs(final String nom, final int blocs)
    {
        return blocs == 0 ? nom : nom + " · " + blocs(blocs);
    }
}
