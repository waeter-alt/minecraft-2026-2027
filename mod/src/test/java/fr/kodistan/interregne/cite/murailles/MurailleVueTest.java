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
                for (int y = 40; y < 170; y++)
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
                for (int y = 40; y < 170; y++)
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
        coupe(porte, dirP, "coupe-porte-z", false, new int[] {0, 9}, 138, 245, 9);
        final MemoryCanvas eastC = build("courtine_1");
        coupe(eastC, dirP, "coupe-est-lane", false, new int[] {243, 244}, -140, -55, 12);
        final MemoryCanvas pontC = build("pont_levis/pont_de_la_porte");
        coupe(pontC, dirP, "coupe-pont-z", false, new int[] {0, 7}, 246, 329, 9);
        final File dir = CiteShots.folder("murailles");
        final MemoryCanvas east = build("courtine_1");
        // East wall (x = 245): profile across it at several z, each seen from the south, countryside on the right
        coupe(east, dir, "coupe-est-a", true, new int[] {-160, -140, -118, -100}, 232, 258, 14);
        coupe(east, dir, "coupe-est-b", true, new int[] {-80, -62, -55, -48}, 232, 258, 14);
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
        final MemoryCanvas east = build("courtine_1");
        final MemoryCanvas toursAll = build("tours");
        final MemoryCanvas eastAll = new MemoryCanvas();
        east.forEach(eastAll::set);
        toursAll.forEach(eastAll::set);
        vue(eastAll, dir, "est-long", 232, -200, 266, -20, 6, 0);
        vue(eastAll, dir, "est-long-int", 232, -200, 266, -20, 6, 2);
        vue(build("courtine_2"), dir, "poste-sud-est", 195, 70, 235, 110, 16, 0, 2);
        vue(east, dir, "est-poste", 232, -150, 262, -110, 14, 0, 2);
        vue(east, dir, "est-mach", 236, -180, 258, -146, 18, 0);
        vue(east, dir, "est-hourd", 236, -70, 258, -36, 18, 0);
        vue(east, dir, "est-porte", 225, -82, 262, -30, 12, 0, 3);
        final MemoryCanvas tours = build("tours");
        vue(tours, dir, "coin-ne", 215, -205, 275, -145, 9, 0, 3);
        vue(tours, dir, "bastion", -22, -325, 22, -285, 14, 0, 2);
        final Rempart rempart = new Rempart(PLAN, TERRAIN::ground);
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
        vue(pont, dir, "pont-sud", -9, 290, 9, 330, 11, 0);
        final MemoryCanvas peage = build("peage/peage_so");
        vue(peage, dir, "peage", -152, 116, -133, 132, 22, 0, 1);
    }
}
