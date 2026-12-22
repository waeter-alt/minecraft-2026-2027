package fr.kodistan.interregne.music;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The imperial city as the music sees it, in one dimension, on every height: the enclosure's polygon plus a
 * {@link #MARGIN}, its towers, and boxes for what reaches out of it (the barbican, and the south gate's bridge from
 * {@link #BRIDGE_START} of its length on, counted from the countryside: Duncan's rule, the theme starts three quarters of
 * the way across). The walls follow the polygon rather than a square around it, so the theme starts at the side gates and
 * the posterns as it does at the south gate, at the entrance, and never in the fields beside the walls.
 *
 * @param dimension the dimension's id ({@code minecraft:overworld})
 * @param walls     the enclosure, world blocks, in order; empty for a zone made of boxes only
 * @param towers    towers standing on the walls (their own margin included)
 * @param boxes     boxes counted whole (their own margin included)
 * @param palace    the imperial palace as one polygon: its platform and the great stair's top terrace
 *                  (from the top of the steps, Duncan's rule of 2026-12-22); empty when the city has no palace
 */
public record CityZone(String dimension, List<Point> walls, List<Circle> towers, List<Box> boxes, List<Point> palace)
{
    /**
     * How far past the palace's edge a player who was in it still counts as in it.
     */
    public static final int PALACE_HYSTERESIS = 4;
    /**
     * Rows of the great stair, from its top, that already belong to the palace: its top terrace, up to the last step of
     * the first flight (GrandEscalier, z 0…9). Duncan, 2026-12-22: the palace starts at the top of the steps.
     */
    public static final int STAIR_TOP = 10;

    /**
     * How far outside the walls the theme already plays, so it starts in the gate's passage rather than behind it.
     */
    public static final int MARGIN = 6;
    /**
     * Once inside, the player has to walk this far past the edge to be counted outside: stepping over the line
     * does not make the theme fade in and out.
     */
    public static final int HYSTERESIS = 8;
    /**
     * Share of the south gate's bridge crossed, from the countryside, where the theme starts.
     */
    public static final double BRIDGE_START = 0.75;

    private static final String TAG_DIMENSION = "dimension";
    private static final String TAG_WALLS = "walls";
    private static final String TAG_TOWERS = "towers";
    private static final String TAG_BOXES = "boxes";
    private static final String TAG_PALACE = "palace";

    public record Point(double x, double z)
    {
    }

    public record Circle(double x, double z, double r)
    {
    }

    public record Box(double minX, double minZ, double maxX, double maxZ)
    {
        boolean contains(final double px, final double pz, final double grow)
        {
            return px >= minX - grow && px <= maxX + grow && pz >= minZ - grow && pz <= maxZ + grow;
        }

        double distance(final double px, final double pz)
        {
            final double dx = Math.max(0, Math.max(minX - px, px - maxX));
            final double dz = Math.max(0, Math.max(minZ - pz, pz - maxZ));
            return Math.hypot(dx, dz);
        }
    }

    public CityZone
    {
        walls = List.copyOf(walls);
        towers = List.copyOf(towers);
        boxes = List.copyOf(boxes);
        palace = List.copyOf(palace);
    }

    /**
     * A zone without a palace.
     */
    public CityZone(final String dimension, final List<Point> walls, final List<Circle> towers, final List<Box> boxes)
    {
        this(dimension, walls, towers, boxes, List.of());
    }

    /**
     * A square of half-side {@code radius} around a point, counted whole: a city built by hand, or a forced test.
     */
    public static CityZone square(final String dimension, final double x, final double z, final double radius)
    {
        return new CityZone(dimension, List.of(), List.of(), List.of(new Box(x - radius, z - radius, x + radius, z + radius)));
    }

    /**
     * Whether a position is inside, given whether the previous check already was.
     */
    public boolean contains(final String dim, final double px, final double pz, final boolean wasInside)
    {
        if (!dimension.equals(dim))
        {
            return false;
        }
        final double grow = wasInside ? HYSTERESIS : 0;
        for (final Box b : boxes)
        {
            if (b.contains(px, pz, grow))
            {
                return true;
            }
        }
        for (final Circle c : towers)
        {
            if (Math.hypot(px - c.x(), pz - c.z()) <= c.r() + grow)
            {
                return true;
            }
        }
        return walls.size() >= 3 && (insideWalls(px, pz) || distanceToWalls(px, pz) <= MARGIN + grow);
    }

    /**
     * Whether a position is in the palace (its platform, and the stair's top terrace), given whether the previous check
     * already was: {@link #PALACE_HYSTERESIS} blocks more to leave than to enter.
     */
    public boolean inPalace(final String dim, final double px, final double pz, final boolean wasInside)
    {
        if (!dimension.equals(dim) || palace.size() < 3)
        {
            return false;
        }
        return insidePolygon(palace, px, pz) || (wasInside && distanceToPolygon(palace, px, pz) <= PALACE_HYSTERESIS);
    }

    /**
     * How far a position stands from the zone, 0 inside (without the hysteresis): for the debug command.
     */
    public double distance(final double px, final double pz)
    {
        if (contains(dimension, px, pz, false))
        {
            return 0;
        }
        double best = Double.MAX_VALUE;
        for (final Box b : boxes)
        {
            best = Math.min(best, b.distance(px, pz));
        }
        for (final Circle c : towers)
        {
            best = Math.min(best, Math.hypot(px - c.x(), pz - c.z()) - c.r());
        }
        if (walls.size() >= 3)
        {
            best = Math.min(best, distanceToWalls(px, pz) - MARGIN);
        }
        return best;
    }

    /**
     * The box around every part: {minX, minZ, maxX, maxZ}.
     */
    public double[] bounds()
    {
        final double[] out = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (final Point p : walls)
        {
            grow(out, p.x() - MARGIN, p.z() - MARGIN, p.x() + MARGIN, p.z() + MARGIN);
        }
        for (final Circle c : towers)
        {
            grow(out, c.x() - c.r(), c.z() - c.r(), c.x() + c.r(), c.z() + c.r());
        }
        for (final Box b : boxes)
        {
            grow(out, b.minX(), b.minZ(), b.maxX(), b.maxZ());
        }
        return out;
    }

    private static void grow(final double[] out, final double minX, final double minZ, final double maxX, final double maxZ)
    {
        out[0] = Math.min(out[0], minX);
        out[1] = Math.min(out[1], minZ);
        out[2] = Math.max(out[2], maxX);
        out[3] = Math.max(out[3], maxZ);
    }

    private boolean insideWalls(final double px, final double pz)
    {
        return insidePolygon(walls, px, pz);
    }

    private static boolean insidePolygon(final List<Point> polygon, final double px, final double pz)
    {
        boolean in = false;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++)
        {
            final Point a = polygon.get(i);
            final Point b = polygon.get(j);
            if ((a.z() > pz) != (b.z() > pz) && px < (b.x() - a.x()) * (pz - a.z()) / (b.z() - a.z()) + a.x())
            {
                in = !in;
            }
        }
        return in;
    }

    private double distanceToWalls(final double px, final double pz)
    {
        return distanceToPolygon(walls, px, pz);
    }

    private static double distanceToPolygon(final List<Point> polygon, final double px, final double pz)
    {
        double best = Double.MAX_VALUE;
        for (int i = 0; i < polygon.size(); i++)
        {
            final Point a = polygon.get(i);
            final Point b = polygon.get((i + 1) % polygon.size());
            final double dx = b.x() - a.x();
            final double dz = b.z() - a.z();
            final double len2 = dx * dx + dz * dz;
            final double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - a.x()) * dx + (pz - a.z()) * dz) / len2));
            best = Math.min(best, Math.hypot(px - (a.x() + t * dx), pz - (a.z() + t * dz)));
        }
        return best;
    }

    /**
     * For the world's saved data and for the client, so the zone survives a restart and reaches the player.
     */
    public CompoundTag save()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putString(TAG_DIMENSION, dimension);
        final ListTag w = new ListTag();
        for (final Point p : walls)
        {
            w.add(numbers(p.x(), p.z()));
        }
        tag.put(TAG_WALLS, w);
        final ListTag t = new ListTag();
        for (final Circle c : towers)
        {
            t.add(numbers(c.x(), c.z(), c.r()));
        }
        tag.put(TAG_TOWERS, t);
        final ListTag b = new ListTag();
        for (final Box x : boxes)
        {
            b.add(numbers(x.minX(), x.minZ(), x.maxX(), x.maxZ()));
        }
        tag.put(TAG_BOXES, b);
        final ListTag pal = new ListTag();
        for (final Point p : palace)
        {
            pal.add(numbers(p.x(), p.z()));
        }
        tag.put(TAG_PALACE, pal);
        return tag;
    }

    private static CompoundTag numbers(final double... v)
    {
        final CompoundTag tag = new CompoundTag();
        for (int i = 0; i < v.length; i++)
        {
            tag.putDouble("v" + i, v[i]);
        }
        return tag;
    }

    /**
     * Reads what {@link #save()} wrote; null for a missing tag, or one with nothing in it (an older save's square zone
     * included: generating the city again sets the new one).
     */
    @Nullable
    public static CityZone load(@Nullable final CompoundTag tag)
    {
        if (tag == null || !tag.contains(TAG_DIMENSION, Tag.TAG_STRING))
        {
            return null;
        }
        final List<Point> walls = new ArrayList<>();
        for (final Tag e : tag.getList(TAG_WALLS, Tag.TAG_COMPOUND))
        {
            final CompoundTag c = (CompoundTag) e;
            walls.add(new Point(c.getDouble("v0"), c.getDouble("v1")));
        }
        final List<Circle> towers = new ArrayList<>();
        for (final Tag e : tag.getList(TAG_TOWERS, Tag.TAG_COMPOUND))
        {
            final CompoundTag c = (CompoundTag) e;
            towers.add(new Circle(c.getDouble("v0"), c.getDouble("v1"), c.getDouble("v2")));
        }
        final List<Box> boxes = new ArrayList<>();
        for (final Tag e : tag.getList(TAG_BOXES, Tag.TAG_COMPOUND))
        {
            final CompoundTag c = (CompoundTag) e;
            boxes.add(new Box(c.getDouble("v0"), c.getDouble("v1"), c.getDouble("v2"), c.getDouble("v3")));
        }
        // A zone saved before the palace had one has no such list: the palace comes back when the city is generated again
        final List<Point> palace = new ArrayList<>();
        for (final Tag e : tag.getList(TAG_PALACE, Tag.TAG_COMPOUND))
        {
            final CompoundTag c = (CompoundTag) e;
            palace.add(new Point(c.getDouble("v0"), c.getDouble("v1")));
        }
        if (walls.size() < 3 && towers.isEmpty() && boxes.isEmpty())
        {
            return null;
        }
        return new CityZone(tag.getString(TAG_DIMENSION), walls, towers, boxes, palace);
    }
}
