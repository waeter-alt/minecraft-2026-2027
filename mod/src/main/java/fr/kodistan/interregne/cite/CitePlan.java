package fr.kodistan.interregne.cite;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The imperial city plan (resource interregne/cite_imperiale/plan.json, also drawn by mod/tools/cite_imperiale/render_plan.py).
 * Coordinates are blocks around the fountain, x east and z south; y values are absolute for a river at Y62.
 * Pure Java on purpose: the terrain can be checked offline (CitePreviewTest) before touching a world.
 */
public final class CitePlan
{
    public static final String RESOURCE = "/interregne/cite_imperiale/plan.json";

    /** A 2D shape: rectangle, circle, ring, arc (ring sector: cx, cz, r1, r2, a0, a1 in degrees from +x toward +z) or polygon. */
    public record Shape(String type, double[] v, double[][] poly)
    {
        public boolean contains(final double x, final double z)
        {
            return switch (type)
            {
                case "rect" -> x >= v[0] && x <= v[2] && z >= v[1] && z <= v[3];
                case "circle" -> Geo.dist(x, z, v[0], v[1]) <= v[2];
                case "ring" -> {
                    final double d = Geo.dist(x, z, v[0], v[1]);
                    yield d >= v[2] && d <= v[3];
                }
                case "arc" -> {
                    final double d = Geo.dist(x, z, v[0], v[1]);
                    yield d >= v[2] && d <= v[3] && inAngle(x, z);
                }
                default -> Geo.inside(poly, x, z);
            };
        }

        /** Distance outside the shape (0 inside). */
        public double outside(final double x, final double z)
        {
            return switch (type)
            {
                case "rect" -> Math.hypot(Math.max(0, Math.max(v[0] - x, x - v[2])), Math.max(0, Math.max(v[1] - z, z - v[3])));
                case "circle" -> Math.max(0, Geo.dist(x, z, v[0], v[1]) - v[2]);
                case "ring" -> Math.max(0, Geo.dist(x, z, v[0], v[1]) - v[3]);
                case "arc" -> {
                    final double d = Geo.dist(x, z, v[0], v[1]);
                    if (inAngle(x, z))
                    {
                        yield Math.max(0, Math.max(v[2] - d, d - v[3]));
                    }
                    yield Math.min(endDistance(v[4], x, z), endDistance(v[5], x, z));
                }
                default -> Geo.inside(poly, x, z) ? 0 : Geo.distToPolyline(poly, true, x, z);
            };
        }

        private boolean inAngle(final double x, final double z)
        {
            final double a = Math.toDegrees(Math.atan2(z - v[1], x - v[0]));
            return a >= v[4] && a <= v[5];
        }

        /** Distance to the straight edge closing the arc at angle a. */
        private double endDistance(final double a, final double x, final double z)
        {
            final double c = Math.cos(Math.toRadians(a));
            final double s = Math.sin(Math.toRadians(a));
            return Geo.distToSegment(x, z, new double[] {v[0] + v[2] * c, v[1] + v[2] * s}, new double[] {v[0] + v[3] * c, v[1] + v[3] * s});
        }
    }

    public record Element(int ref, String name, String kind, int y, Shape shape)
    {
    }

    public record Line(String name, double[][] points, double width)
    {
    }

    public record Area(String name, String kind, int y, double[][] poly)
    {
    }

    public record Tower(double x, double z, double r)
    {
    }

    public final List<Area>    terrain       = new ArrayList<>();
    public final List<Line>    roads         = new ArrayList<>();
    public final List<Line>    canals        = new ArrayList<>();
    public final List<Element> elements      = new ArrayList<>();
    public final List<Line>    innerWalls    = new ArrayList<>();
    public final List<Tower>   towers        = new ArrayList<>();
    public double[][]          hexagon;
    public double[][]          river;
    public double              riverWidth;
    public int                 riverY;
    public int                 wallHeight;

    public static CitePlan load()
    {
        try (InputStream in = CitePlan.class.getResourceAsStream(RESOURCE))
        {
            if (in == null)
            {
                throw new IllegalStateException("Missing " + RESOURCE);
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
            {
                return parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
        }
        catch (final IOException e)
        {
            throw new IllegalStateException("Cannot read " + RESOURCE, e);
        }
    }

    static CitePlan parse(final JsonObject root)
    {
        final CitePlan plan = new CitePlan();
        for (final JsonElement e : root.getAsJsonArray("terrain"))
        {
            final JsonObject o = e.getAsJsonObject();
            plan.terrain.add(new Area(o.get("name").getAsString(), o.get("kind").getAsString(), o.get("y").getAsInt(), points(o.getAsJsonArray("poly"))));
        }
        final JsonObject river = root.getAsJsonObject("fleuve");
        plan.river = points(river.getAsJsonArray("points"));
        plan.riverWidth = river.get("largeur").getAsDouble();
        plan.riverY = river.get("y").getAsInt();

        final JsonObject wall = root.getAsJsonObject("enceinte");
        plan.hexagon = points(wall.getAsJsonArray("hexagone"));
        plan.wallHeight = wall.get("hauteur").getAsInt();
        for (final JsonElement e : wall.getAsJsonArray("tours"))
        {
            final JsonObject o = e.getAsJsonObject();
            final JsonArray c = o.getAsJsonArray("c");
            plan.towers.add(new Tower(c.get(0).getAsDouble(), c.get(1).getAsDouble(), o.get("r").getAsDouble()));
        }
        for (final JsonElement e : wall.getAsJsonArray("murs_interieurs"))
        {
            final JsonObject o = e.getAsJsonObject();
            plan.innerWalls.add(new Line(o.get("name").getAsString(), points(o.getAsJsonArray("line")), 4));
        }
        for (final JsonElement e : root.getAsJsonArray("routes"))
        {
            final JsonObject o = e.getAsJsonObject();
            plan.roads.add(new Line(o.get("name").getAsString(), points(o.getAsJsonArray("line")), o.get("largeur").getAsDouble()));
        }
        for (final JsonElement e : root.getAsJsonArray("eau"))
        {
            final JsonObject o = e.getAsJsonObject();
            if (o.has("line"))
            {
                plan.canals.add(new Line(o.get("name").getAsString(), points(o.getAsJsonArray("line")), o.get("largeur").getAsDouble()));
            }
        }
        for (final JsonElement e : root.getAsJsonArray("elements"))
        {
            final JsonObject o = e.getAsJsonObject();
            plan.elements.add(new Element(o.get("ref").getAsInt(), o.get("name").getAsString(), o.get("kind").getAsString(), o.get("y").getAsInt(), shape(o)));
        }
        return plan;
    }

    private static Shape shape(final JsonObject o)
    {
        for (final String type : new String[] {"rect", "circle", "ring", "arc"})
        {
            if (o.has(type))
            {
                final JsonArray a = o.getAsJsonArray(type);
                final double[] v = new double[a.size()];
                for (int i = 0; i < v.length; i++)
                {
                    v[i] = a.get(i).getAsDouble();
                }
                return new Shape(type, v, null);
            }
        }
        return new Shape("poly", null, points(o.getAsJsonArray("poly")));
    }

    private static double[][] points(final JsonArray array)
    {
        final double[][] pts = new double[array.size()][];
        for (int i = 0; i < pts.length; i++)
        {
            final JsonArray p = array.get(i).getAsJsonArray();
            pts[i] = new double[] {p.get(0).getAsDouble(), p.get(1).getAsDouble()};
        }
        return pts;
    }

    /** Small geometry helpers shared by the terrain and wall models. */
    public static final class Geo
    {
        private Geo()
        {
        }

        public static double dist(final double ax, final double az, final double bx, final double bz)
        {
            return Math.hypot(ax - bx, az - bz);
        }

        public static double distToSegment(final double x, final double z, final double[] a, final double[] b)
        {
            final double dx = b[0] - a[0];
            final double dz = b[1] - a[1];
            final double len2 = dx * dx + dz * dz;
            final double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / len2));
            return dist(x, z, a[0] + t * dx, a[1] + t * dz);
        }

        public static double distToPolyline(final double[][] pts, final boolean closed, final double x, final double z)
        {
            double best = Double.MAX_VALUE;
            final int n = closed ? pts.length : pts.length - 1;
            for (int i = 0; i < n; i++)
            {
                best = Math.min(best, distToSegment(x, z, pts[i], pts[(i + 1) % pts.length]));
            }
            return best;
        }

        public static boolean inside(final double[][] poly, final double x, final double z)
        {
            boolean in = false;
            for (int i = 0, j = poly.length - 1; i < poly.length; j = i++)
            {
                if ((poly[i][1] > z) != (poly[j][1] > z) && x < (poly[j][0] - poly[i][0]) * (z - poly[i][1]) / (poly[j][1] - poly[i][1]) + poly[i][0])
                {
                    in = !in;
                }
            }
            return in;
        }

        /** 0 outside, 1 when at least {@code ramp} blocks inside the polygon, smooth in between. */
        public static double weightInside(final double[][] poly, final double x, final double z, final double ramp)
        {
            if (!inside(poly, x, z))
            {
                return 0;
            }
            return smooth(Math.min(1, distToPolyline(poly, true, x, z) / ramp));
        }

        public static double smooth(final double t)
        {
            final double c = Math.max(0, Math.min(1, t));
            return c * c * (3 - 2 * c);
        }

        /** Whether segment p1-p2 crosses segment q1-q2. */
        public static boolean crosses(final double[] p1, final double[] p2, final double[] q1, final double[] q2)
        {
            final double d1 = cross(q1, q2, p1);
            final double d2 = cross(q1, q2, p2);
            final double d3 = cross(p1, p2, q1);
            final double d4 = cross(p1, p2, q2);
            return (d1 > 0) != (d2 > 0) && (d3 > 0) != (d4 > 0);
        }

        private static double cross(final double[] a, final double[] b, final double[] c)
        {
            return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
        }

        /** Crossing point of the two segments (call only when {@link #crosses} is true). */
        public static double[] intersection(final double[] p1, final double[] p2, final double[] q1, final double[] q2)
        {
            final double rx = p2[0] - p1[0];
            final double rz = p2[1] - p1[1];
            final double sx = q2[0] - q1[0];
            final double sz = q2[1] - q1[1];
            final double t = ((q1[0] - p1[0]) * sz - (q1[1] - p1[1]) * sx) / (rx * sz - rz * sx);
            return new double[] {p1[0] + t * rx, p1[1] + t * rz};
        }
    }
}
