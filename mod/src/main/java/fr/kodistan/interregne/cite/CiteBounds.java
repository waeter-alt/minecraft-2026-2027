package fr.kodistan.interregne.cite;

/**
 * The area the city generator works on, in plan coordinates: terrain, street grid and clearance grid all cover it. Read
 * once from the "bornes" key of plan.json, which mod/tools/cite_imperiale/reduire_plan.py derives from the countryside
 * (forest, rocks, fields, hamlets) plus margins, so the walls can move without three copies of the same numbers drifting
 * apart.
 */
public final class CiteBounds
{
    /** Over this many blocks from the edge of the area, the relief slopes down (or up) to the world's own ground: the walls stay clear of it. */
    public static final int FADE = 140;
    public static final int MIN_X;
    public static final int MAX_X;
    public static final int MIN_Z;
    public static final int MAX_Z;

    /**
     * Used while plan.json has no "bornes" yet, so a plan written before reduire_plan.py still loads instead of failing
     * every class that reads the bounds. CiteBoundsTest fails until the key is there.
     */
    static final int[] DEFAULT = {-520, 560, -440, 470}; // reduction: inchangé, la campagne qui fixe les bornes ne rétrécit pas

    static
    {
        final int[] read = CitePlan.bounds(CitePlan.readRoot());
        final int[] b = read != null ? read : DEFAULT;
        MIN_X = b[0];
        MAX_X = b[1];
        MIN_Z = b[2];
        MAX_Z = b[3];
    }

    private CiteBounds()
    {
    }
}
