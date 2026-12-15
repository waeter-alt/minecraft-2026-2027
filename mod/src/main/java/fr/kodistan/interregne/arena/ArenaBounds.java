package fr.kodistan.interregne.arena;

/**
 * Where an arena ends, Smash Bros' way (demande de Duncan du 2026-12-12) : out of an arena's box by its sides or its
 * top, a player or a dummy is dead, as under {@code mortSous}. The box ({@code boite}) holds the whole arena, inner
 * platforms, pads' arcs and safe zones included (the verifier checks the arcs), so a jump from a platform never leaves
 * it: only a throw does, the bat's above all. Its bottom is not a limit here: {@code mortSous} is that one, set per
 * arena. No game class, so JUnit can check it.
 */
public final class ArenaBounds
{
    /** Blocks past the box before it counts: brushing the edge of the box is not leaving it. */
    public static final double MARGIN = 2;

    private ArenaBounds()
    {
    }

    /**
     * Whether a point is out of an arena, by its sides or above it.
     *
     * @param minX the box's block bounds, inclusive, as a BoundingBox gives them
     */
    public static boolean out(final int minX, final int minZ, final int maxX, final int maxY, final int maxZ, final double x, final double y,
      final double z)
    {
        return x < minX - MARGIN || x > maxX + 1 + MARGIN || z < minZ - MARGIN || z > maxZ + 1 + MARGIN || y > maxY + 1 + MARGIN;
    }

    public static boolean out(final ArenaDefinition arena, final double x, final double y, final double z)
    {
        return out(arena.box().minX(), arena.box().minZ(), arena.box().maxX(), arena.box().maxY(), arena.box().maxZ(), x, y, z);
    }
}
