package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds camera poses (world coordinates, fountain at 3000 -26 0) that really see the banker, the croupier and the three
 * open-air landmarks: the standing cell is free, has headroom, and the line to the target crosses no solid block.
 * Writes build/cite-poses.txt in the RouteShot format. Run: ./gradlew test --tests "*CitePoses*"
 */
class CitePoses
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final int         OX      = 3000;
    private static final int         OFF     = -104;

    private static boolean solid(final MemoryCanvas c, final int x, final int y, final int z)
    {
        final BlockState s = c.get(x, y, z);
        if (c.drawn(x, y, z))
        {
            return !s.isAir() && s.canOcclude();
        }
        return y <= TERRAIN.ground(x, z);
    }

    private static boolean free(final MemoryCanvas c, final int x, final int y, final int z)
    {
        return !solid(c, x, y, z);
    }

    private static boolean sees(final MemoryCanvas c, final double ex, final double ey, final double ez, final double tx, final double ty, final double tz)
    {
        final int n = (int) (Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez)) * 4);
        for (int i = 1; i < n * 0.88; i++)
        {
            final double t = (double) i / n;
            if (solid(c, (int) Math.floor(ex + (tx - ex) * t), (int) Math.floor(ey + (ty - ey) * t), (int) Math.floor(ez + (tz - ez) * t)))
            {
                return false;
            }
        }
        return true;
    }

    @Test
    void find() throws Exception
    {
        final List<String> out = new ArrayList<>();
        for (final Job job : CiteRegistry.get().allJobs(PLAN))
        {
            final String n = job.name();
            final boolean indoor = n.contains("banque") || n.contains("casino");
            final boolean outdoor = n.contains("statue") || n.contains("kiosque") || n.contains("belvedere");
            if (!indoor && !outdoor)
            {
                continue;
            }
            final MemoryCanvas c = job.build(PLAN, TERRAIN);
            double tx, ty, tz;
            String label = n.replace('/', '_');
            final int[] b = c.bounds();
            if (indoor)
            {
                Marker m = null;
                for (final Marker k : c.markers())
                {
                    if (k.kind() == Marker.Kind.PNJ && (k.id().contains("banqu") || k.id().contains("croup")))
                    {
                        m = k;
                    }
                }
                if (m == null)
                {
                    for (final Marker k : c.markers())
                    {
                        if (k.kind() == Marker.Kind.PNJ)
                        {
                            m = k;
                        }
                    }
                }
                if (m == null)
                {
                    out.add("# " + n + " : aucun PNJ");
                    continue;
                }
                tx = m.x() + .5;
                ty = m.y() + 2.2;
                tz = m.z() + .5;
                label += "_" + m.id();
            }
            else
            {
                tx = (b[0] + b[3]) / 2.0 + .5;
                tz = (b[2] + b[5]) / 2.0 + .5;
                ty = b[1] + (b[4] - b[1]) * 0.6 + 1;
            }
            // Best pose: indoors close and roofed, outdoors 10-18 away; prefer a downward look and a clear view
            double bestScore = -1e9;
            String best = null;
            final int r = indoor ? 9 : 26;
            for (int x = (int) tx - r; x <= tx + r; x++)
            {
                for (int z = (int) tz - r; z <= tz + r; z++)
                {
                    final double d = Math.hypot(x + .5 - tx, z + .5 - tz);
                    if (d < (indoor ? 2.5 : 9) || d > r)
                    {
                        continue;
                    }
                    for (int y = TERRAIN.ground(x, z) + 1; y <= TERRAIN.ground(x, z) + 2; y++)
                    {
                        if (!solid(c, x, y - 1, z) || !free(c, x, y, z) || !free(c, x, y + 1, z) || !free(c, x, y + 2, z))
                        {
                            continue;
                        }
                        final double ey = y + 1.62;
                        if (indoor)
                        {
                            boolean roofed = false;
                            for (int h = y + 3; h < y + 12; h++)
                            {
                                roofed |= solid(c, x, h, z);
                            }
                            if (!roofed)
                            {
                                continue;
                            }
                        }
                        if (!sees(c, x + .5, ey, z + .5, tx, ty, tz))
                        {
                            continue;
                        }
                        // Not too close to a wall: a 1-block margin of free cells around
                        int margin = 0;
                        for (int dx = -1; dx <= 1; dx++)
                        {
                            for (int dz = -1; dz <= 1; dz++)
                            {
                                margin += free(c, x + dx, y, z + dz) && free(c, x + dx, y + 1, z + dz) ? 1 : 0;
                            }
                        }
                        if (margin < (indoor ? 9 : 6))
                        {
                            continue;
                        }
                        final double score = -Math.abs(d - (indoor ? 4 : 13)) + (indoor ? 0 : (ey - ty) * .05);
                        if (score > bestScore)
                        {
                            bestScore = score;
                            final double yaw = Math.toDegrees(Math.atan2(-(tx - (x + .5)), tz - (z + .5)));
                            final double pitch = Math.toDegrees(-Math.atan2(ty - ey, d));
                            best = String.format(java.util.Locale.ROOT, "%s %.1f %.1f %.1f %.1f %.1f", label, OX + x + .5, ey + OFF, z + .5, yaw, pitch);
                        }
                    }
                }
            }
            out.add(best == null ? "# " + label + " : AUCUNE POSE" : best);
        }
        File build = new File(CitePoses.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        try (PrintWriter w = new PrintWriter(new File(build, "cite-poses.txt"), "UTF-8"))
        {
            out.forEach(w::println);
        }
        out.forEach(System.out::println);
    }
}
