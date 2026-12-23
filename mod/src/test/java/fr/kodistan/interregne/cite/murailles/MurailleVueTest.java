package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import org.junit.jupiter.api.Test;

import java.io.File;

/** Crops of the ramparts drawn to build/cite-shots/murailles in true colours, to look at. */
class MurailleVueTest
{
    static final CitePlan    PLAN    = CitePlan.load();
    static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    static final Rempart     REMPART = new Rempart(PLAN, TERRAIN::ground);

    /** The east side wall of the enclosure (from the north-east corner tower to the south-east one), read in plan.hexagon. */
    static Rempart.Cote eastWall()
    {
        for (final Rempart.Cote w : REMPART.cotes)
        {
            if (Courtines.linksCorners(REMPART, w) && w.seg.a[0] + w.seg.b[0] > 0)
            {
                return w;
            }
        }
        throw new IllegalStateException("no east side wall in the plan");
    }

    /** The outer wall that starts where this one ends. */
    static Rempart.Cote next(final Rempart.Cote w)
    {
        for (final Rempart.Cote o : REMPART.cotes)
        {
            if (o.outer && Math.hypot(o.seg.a[0] - w.seg.b[0], o.seg.a[1] - w.seg.b[1]) < 1)
            {
                return o;
            }
        }
        throw new IllegalStateException("no wall after " + w.index);
    }

    /** {x0, z0, x1, z1} round the part of a wall between s0 and s1 along it and d0 and d1 across it (d positive toward the countryside). */
    static int[] box(final Rempart.Cote w, final double s0, final double s1, final double d0, final double d1)
    {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (final double s : new double[] {s0, s1})
        {
            for (final double d : new double[] {d0, d1})
            {
                final double[] p = w.at(s, d);
                x0 = Math.min(x0, (int) Math.floor(p[0]));
                z0 = Math.min(z0, (int) Math.floor(p[1]));
                x1 = Math.max(x1, (int) Math.ceil(p[0]));
                z1 = Math.max(z1, (int) Math.ceil(p[1]));
            }
        }
        return new int[] {x0, z0, x1, z1};
    }

    /** Where the side gate opens the wall, along it. */
    static double gate(final Rempart.Cote w)
    {
        double best = w.seg.length / 2;
        double half = -1;
        for (final fr.kodistan.interregne.cite.CiteWalls.Opening o : w.seg.openings)
        {
            if (o.half() > half)
            {
                half = o.half();
                best = o.s();
            }
        }
        return best;
    }

    static void vue(final MemoryCanvas c, final File dir, final String name, final int[] b, final int scale, final int... rots)
    {
        vue(c, dir, name, b[0], b[1], b[2], b[3], scale, rots);
    }

    /** Profiles across a wall at several places along it, each seen from the south: one shot per place, named name-1, name-2… */
    static void coupesTravers(final MemoryCanvas c, final File dir, final String name, final Rempart.Cote w, final double[] at, final int scale)
    {
        int i = 0;
        for (final double s : at)
        {
            final int[] b = box(w, s, s, -13, 13);
            final int z = (int) Math.floor(w.at(s, 0)[1]);
            coupe(c, dir, name + "-" + ++i, true, new int[] {z}, b[0], b[2], scale);
        }
    }

    static MemoryCanvas build(final String id)
    {
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            if (job.name().equals(id))
            {
                return job.build(PLAN, TERRAIN);
            }
        }
        throw new IllegalArgumentException(id);
    }

    static void vue(final MemoryCanvas c, final File dir, final String name, final int x0, final int z0, final int x1, final int z1, final int scale, final int... rots)
    {
        int y0 = Integer.MAX_VALUE;
        int y1 = Integer.MIN_VALUE;
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                for (int y = 40; y < 230; y++)
                {
                    if (!c.get(x, y, z).isAir())
                    {
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                }
            }
        }
        for (final int rot : rots)
        {
            CiteShots.write(Vue.iso(c, x0, z0, x1, z1, y0, y1, rot, scale), new File(dir, name + "-r" + rot + ".png"));
        }
    }

    static void coupe(final MemoryCanvas c, final File dir, final String name, final boolean alongX, final int[] fixed, final int a0, final int a1, final int scale)
    {
        int y0 = Integer.MAX_VALUE;
        int y1 = Integer.MIN_VALUE;
        for (final int f : fixed)
        {
            for (int a = a0; a <= a1; a++)
            {
                for (int y = 40; y < 230; y++)
                {
                    if (!(alongX ? c.get(a, y, f) : c.get(f, y, a)).isAir())
                    {
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                }
            }
        }
        CiteShots.write(Vue.coupe(c, alongX, fixed, a0, a1, y0, y1 + 1, scale), new File(dir, name + ".png"));
    }

    @Test
    void coupes()
    {
        final File dirP = CiteShots.folder("murailles");
        final MemoryCanvas porte = build("porte_sud/porte_principale_et_barbacane_pont");
        coupe(porte, dirP, "coupe-porte-x", true, new int[] {146, 153, 158}, -21, 20, 12);
        coupe(porte, dirP, "coupe-porte-z", false, new int[] {0, 9}, 138, 245, 9); // reduction: inchangé, fin de la barbacane (porte sud fixe), pas un mur latéral
        final Rempart.Cote eastWall = eastWall();
        final double g = gate(eastWall);
        final MemoryCanvas eastC = build("courtine_" + eastWall.index);
        // Along the wall walk, from the inner face: two columns, from a third of the way down to the side gate
        final double[] lane0 = eastWall.at(Math.min(35, g / 3), -2);
        final double[] lane1 = eastWall.at(g, -2);
        final int laneX = (int) Math.floor((lane0[0] + lane1[0]) / 2);
        coupe(eastC, dirP, "coupe-est-lane", false, new int[] {laneX, laneX + 1}, (int) Math.floor(Math.min(lane0[1], lane1[1])), (int) Math.ceil(Math.max(lane0[1], lane1[1])), 12);
        final MemoryCanvas pontC = build("pont_levis/pont_de_la_porte");
        coupe(pontC, dirP, "coupe-pont-z", false, new int[] {0, 7}, 246, 329, 9);
        final File dir = CiteShots.folder("murailles");
        final MemoryCanvas east = build("courtine_" + eastWall.index);
        // East side wall: profile across it at several places, each seen from the south, countryside on the right; a: north of the side
        // gate, b: round the side gate
        coupesTravers(east, dir, "coupe-est-a", eastWall, new double[] {15, 35, 57, 75}, 14);
        coupesTravers(east, dir, "coupe-est-b", eastWall, new double[] {g - 25, g - 7, g, g + 7}, 14);
    }

    /**
     * The towers at twice their height (conception cite-b2a §2.3): one of each kind seen whole, and cut through the middle both
     * ways to see the storeys, the ladders and the spiral stair; a stretch of side wall with its arcades and covered walk.
     */
    @Test
    void toursB2a()
    {
        final File dir = CiteShots.folder("murailles/b2a");
        final MemoryCanvas tours = build("tours");
        for (final Rempart.Kind kind : new Rempart.Kind[] {Rempart.Kind.FLANC, Rempart.Kind.JONCTION, Rempart.Kind.COIN, Rempart.Kind.BASTION})
        {
            final Rempart.Round t = REMPART.rounds(kind).get(0);
            final String n = kind.name().toLowerCase(java.util.Locale.ROOT);
            final int m = t.r() + 4;
            vue(tours, dir, "tour-" + n, t.x() - m, t.z() - m, t.x() + m, t.z() + m, Math.max(5, 160 / (2 * m)), 0, 2);
            coupe(tours, dir, "coupe-tour-" + n + "-x", true, new int[] {t.z()}, t.x() - m, t.x() + m, Math.max(5, 200 / (2 * m)));
            coupe(tours, dir, "coupe-tour-" + n + "-z", false, new int[] {t.x()}, t.z() - m, t.z() + m, Math.max(5, 200 / (2 * m)));
        }
        final Rempart.Cote w = eastWall();
        final MemoryCanvas east = new MemoryCanvas();
        build("courtine_" + w.index).forEach(east::set);
        tours.forEach(east::set);
        vue(east, dir, "courtine-est-face", box(w, 0, Math.min(w.seg.length, 120), -10, 14), 7, 0, 1);
        vue(east, dir, "courtine-est-ville", box(w, 0, Math.min(w.seg.length, 120), -10, 14), 7, 2, 3);
        coupesTravers(east, dir, "coupe-courtine-est", w, new double[] {40, 75, 110}, 14);
    }

    /** The joint of the V wall and the palace wall (west), both faces, to see what hangs on them. */
    @Test
    void jonctionMurPalais()
    {
        final File dir = CiteShots.folder("murailles");
        final MemoryCanvas all = new MemoryCanvas();
        for (int i = 6; i < 10; i++)
        {
            build("courtine_" + i).forEach(all::set);
        }
        build("tours").forEach(all::set);
        vue(all, dir, "jonction-ouest", -95, -150, -25, -90, 12, 0, 1, 2, 3);
        vue(all, dir, "mur-palais-ouest", -150, -170, -50, -120, 8, 0, 3);
    }

    @Test
    void vues()
    {
        final File dir = CiteShots.folder("murailles");
        // The east side wall and its corners, read in the plan (plan.hexagon, corner towers), so the shots follow the enclosure
        final Rempart.Cote w = eastWall();
        final Rempart.Cote south = next(w);
        final double g = gate(w);
        final MemoryCanvas east = build("courtine_" + w.index);
        final MemoryCanvas toursAll = build("tours");
        final MemoryCanvas eastAll = new MemoryCanvas();
        east.forEach(eastAll::set);
        toursAll.forEach(eastAll::set);
        vue(eastAll, dir, "est-long", box(w, -25, g + 35, -13, 21), 6, 0);
        vue(eastAll, dir, "est-long-int", box(w, -25, g + 35, -13, 21), 6, 2);
        // The guard post at the south-east corner, on the wall toward the south gate
        final int[] se = {(int) Math.round(south.seg.a[0]), (int) Math.round(south.seg.a[1])};
        vue(build("courtine_" + south.index), dir, "poste-sud-est", se[0] - 50, se[1] - 10, se[0] - 10, se[1] + 30, 16, 0, 2);
        vue(east, dir, "est-poste", box(w, 25, 65, -13, 17), 14, 0, 2);
        vue(east, dir, "est-mach", box(w, -5, 29, -9, 13), 18, 0);
        final Courtines.Feature[] f = Courtines.features(REMPART, w);
        int h0 = -1;
        int h1 = -1;
        for (int s = 0; s < f.length && (h0 < 0 || f[s] == Courtines.Feature.HOURD); s++)
        {
            if (f[s] == Courtines.Feature.HOURD)
            {
                h0 = h0 < 0 ? s : h0;
                h1 = s;
            }
        }
        if (h0 >= 0)
        {
            vue(east, dir, "est-hourd", box(w, h0 - 2, h1 + 2, -9, 13), 18, 0);
        }
        final int[] porte = box(w, g - 27, g + 25, -20, 17);
        vue(east, dir, "est-porte", porte, 12, 0, 3);
        final MemoryCanvas tours = build("tours");
        final int[] ne = {(int) Math.round(w.seg.a[0]), (int) Math.round(w.seg.a[1])};
        vue(tours, dir, "coin-ne", ne[0] - 30, ne[1] - 30, ne[0] + 30, ne[1] + 30, 9, 0, 3);
        vue(tours, dir, "bastion", -22, -325, 22, -285, 14, 0, 2);
        final Rempart rempart = REMPART;
        int shown = 0;
        for (final Rempart.Round t : rempart.rounds(Rempart.Kind.FLANC))
        {
            if (shown++ < 3)
            {
                vue(tours, dir, "flanc" + shown, t.x() - 12, t.z() - 12, t.x() + 12, t.z() + 12, 16, 0, 2);
            }
        }
        for (final Rempart.Round t : rempart.rounds(Rempart.Kind.JONCTION))
        {
            vue(tours, dir, "jonction", t.x() - 13, t.z() - 13, t.x() + 13, t.z() + 13, 14, 0);
            break;
        }
        final MemoryCanvas gate = build("porte_sud/porte_principale_et_barbacane_pont");
        vue(gate, dir, "porte-chatelet", -22, 138, 21, 175, 14, 0, 1);
        vue(gate, dir, "porte-barbacane", -14, 160, 14, 246, 9, 0, 1);
        final MemoryCanvas pont = build("pont_levis/pont_de_la_porte");
        vue(pont, dir, "pont-levis", -9, 246, 9, 300, 11, 0, 1);
        vue(pont, dir, "pont-sud", -9, 290, 9, 330, 11, 0); // reduction: inchangé, pont de la porte sud (fixe)
        final MemoryCanvas peage = build("peage/peage_so");
        final double[] pb = PLAN.element("peage_so").shape().bounds();
        vue(peage, dir, "peage", (int) Math.floor(pb[0]) - 2, (int) Math.floor(pb[1]) - 2, (int) Math.ceil(pb[2]) + 2, (int) Math.ceil(pb[3]) + 2, 22, 0, 1);
    }
}
