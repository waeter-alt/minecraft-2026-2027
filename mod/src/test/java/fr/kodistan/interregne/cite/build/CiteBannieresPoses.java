package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.build.CiteScene.Part;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlock;
import fr.kodistan.interregne.cite.murailles.Pierre;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Camera poses in front of the medium cloth banners of the ramparts (reliquat B2 R8), searched in the whole city: the first
 * poses of the R8 proof were taken from the wrong side of the wall (the banners of the south outer gate face the city, the
 * camera stood outside) or inside a tower. Each pose here stands on the side the cloth faces, in the air (spectator), with
 * the whole cloth in sight: its rod and its two lower corners.
 * <p>
 * Writes build/cite-shots/bannieres/poses-bannieres.txt (RouteShot format, a warm-up pose at noon first) and
 * bannieres.txt, every rampart banner in world coordinates. Run: ./gradlew test --tests "*CiteBannieresPoses*"
 */
class CiteBannieresPoses
{
    private static final CiteScene SCENE = CiteScene.get();
    private static final int OX = 3000;
    private static final int OFF = -104;

    /** The north-west corner tower: the one of the first R8 poses (world 2754 -196). */
    private static final int NO_X = 2754 - OX;
    private static final int NO_Z = -196;

    private record Banner(String job, int x, int y, int z, Direction out)
    {
        String world()
        {
            return String.format(Locale.ROOT, "%s %d %d %d %s", job, OX + x, y + OFF, z, out.getSerializedName());
        }
    }

    private static boolean rampart(final String job)
    {
        final String id = job.contains("/") ? job.substring(0, job.indexOf('/')) : job;
        return id.equals("tours") || id.equals("portes_de_ville") || id.equals("porte_sud") || id.equals("pont_levis") || id.equals("peage")
          || id.startsWith("courtine_");
    }

    private static String family(final String job)
    {
        final String id = job.contains("/") ? job.substring(0, job.indexOf('/')) : job;
        return id.startsWith("courtine_") ? "courtine" : id;
    }

    /** Where the cloth is: its rod at the top of the anchor block, its lower edge {@link Pierre#BANNIERE_RANGS} rows down; the centre last. */
    private static double[][] cloth(final Banner b)
    {
        final Direction side = b.out().getClockWise();
        final double fx = b.x() + .5 + b.out().getStepX() * .3;
        final double fz = b.z() + .5 + b.out().getStepZ() * .3;
        final double low = b.y() + 1 - Pierre.BANNIERE_RANGS + .3;
        return new double[][] {
          {fx, b.y() + .8, fz},
          {fx + side.getStepX() * .8, low, fz + side.getStepZ() * .8},
          {fx - side.getStepX() * .8, low, fz - side.getStepZ() * .8},
          {fx, (b.y() + .8 + low) / 2, fz}};
    }

    /** The best pose in front of the banner (RouteShot line), or null when no free cell sees the whole cloth. */
    private static String pose(final Banner b, final String name)
    {
        final double[][] t = cloth(b);
        final double[] c = t[3];
        final Direction side = b.out().getClockWise();
        String best = null;
        double bestScore = -1e9;
        for (double d = 6; d <= 16; d += 1)
        {
            for (double s = -4; s <= 4; s += 1)
            {
                for (double h = -4; h <= 4; h += 1)
                {
                    final double ex = c[0] + b.out().getStepX() * d + side.getStepX() * s;
                    final double ey = c[1] + h;
                    final double ez = c[2] + b.out().getStepZ() * d + side.getStepZ() * s;
                    if (!SCENE.roomyEye(ex, ey, ez))
                    {
                        continue;
                    }
                    boolean all = true;
                    for (final double[] p : t)
                    {
                        all &= SCENE.sees(ex, ey, ez, p[0], p[1], p[2], 0.4);
                    }
                    if (!all)
                    {
                        continue;
                    }
                    final double score = -Math.abs(d - 10) * .5 - Math.abs(s) * .4 - Math.abs(h) * .3;
                    if (score > bestScore)
                    {
                        bestScore = score;
                        final double yaw = Math.toDegrees(Math.atan2(-(c[0] - ex), c[2] - ez));
                        final double pitch = Math.toDegrees(Math.atan2(ey - c[1], Math.hypot(c[0] - ex, c[2] - ez)));
                        best = String.format(Locale.ROOT, "%s %.1f %.1f %.1f %.1f %.1f", name, OX + ex, ey + OFF, ez, yaw, pitch);
                    }
                }
            }
        }
        return best;
    }

    /** {@code n} banners spread along the list. */
    private static List<Banner> spread(final List<Banner> list, final int n)
    {
        final List<Banner> out = new ArrayList<>();
        final int k = Math.min(n, list.size());
        for (int i = 0; i < k; i++)
        {
            out.add(list.get((int) ((i + .5) * list.size() / k)));
        }
        return out;
    }

    private static List<Banner> seen(final Map<String, List<Banner>> byFamily, final String family, final Map<Banner, String> view)
    {
        final List<Banner> out = new ArrayList<>();
        for (final Banner b : byFamily.getOrDefault(family, List.of()))
        {
            if (view.containsKey(b))
            {
                out.add(b);
            }
        }
        return out;
    }

    @Test
    void poses() throws IOException
    {
        final Map<String, List<Banner>> byFamily = new LinkedHashMap<>();
        for (final Part part : SCENE.parts)
        {
            final String job = part.job().name();
            if (!rampart(job))
            {
                continue;
            }
            part.canvas().forEach((x, y, z, s) -> {
                if (s.getBlock() instanceof BanniereTissuBlock && BanniereTissuBlock.taille(s) == BanniereTissuBlock.Taille.MOYENNE)
                {
                    byFamily.computeIfAbsent(family(job), k -> new ArrayList<>()).add(new Banner(job, x, y, z, s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
                }
            });
        }
        // Every banner gets its search: one that no free cell sees face-on, within 16 blocks, is listed (sans-vue.txt)
        final List<String> all = new ArrayList<>();
        final List<String> unseen = new ArrayList<>();
        final Map<Banner, String> view = new LinkedHashMap<>();
        byFamily.forEach((f, list) -> {
            list.sort(Comparator.comparingInt(Banner::z).thenComparingInt(Banner::x).thenComparingInt(Banner::y));
            for (final Banner b : list)
            {
                all.add(b.world());
                final String p = pose(b, "r8");
                if (p == null)
                {
                    unseen.add(b.world());
                }
                else
                {
                    view.put(b, p.substring(3));
                }
            }
        });

        // What the control asked to see: the south gate, the north-west tower's drum, a curtain; then one or two of each other kind
        final List<Banner> chosen = new ArrayList<>();
        final List<Banner> sud = seen(byFamily, "porte_sud", view);
        chosen.addAll(spread(sud, 6));
        final List<Banner> tours = seen(byFamily, "tours", view);
        tours.sort(Comparator.comparingDouble(b -> Math.hypot(b.x() - NO_X, b.z() - NO_Z)));
        chosen.addAll(tours.subList(0, Math.min(4, tours.size())));
        final List<Banner> courtines = seen(byFamily, "courtine", view);
        chosen.addAll(spread(courtines, 4));
        chosen.addAll(spread(seen(byFamily, "portes_de_ville", view), 2));
        chosen.addAll(spread(seen(byFamily, "pont_levis", view), 1));
        chosen.addAll(spread(seen(byFamily, "peage", view), 1));

        final List<String> lines = new ArrayList<>();
        lines.add("# R8 : bannieres moyennes des remparts, camera du cote ou pend le tissu (CiteBannieresPoses)");
        lines.add("chauffe_r8 3000.0 -23.38 27.0 180 0 6000");
        final Map<String, Integer> n = new LinkedHashMap<>();
        for (final Banner b : chosen)
        {
            final int i = n.merge(family(b.job()), 1, Integer::sum);
            lines.add("# " + b.world());
            lines.add("r8_" + family(b.job()) + "_" + i + " " + view.get(b));
        }
        final File dir = CiteShots.folder("bannieres");
        Files.writeString(new File(dir, "poses-bannieres.txt").toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        Files.writeString(new File(dir, "bannieres.txt").toPath(), String.join("\n", all) + "\n", StandardCharsets.UTF_8);
        Files.writeString(new File(dir, "sans-vue.txt").toPath(), String.join("\n", unseen) + "\n", StandardCharsets.UTF_8);
        final StringBuilder counts = new StringBuilder();
        byFamily.forEach((f, list) -> counts.append(' ').append(f).append('=').append(list.size()));
        System.out.println("[r8] bannieres moyennes :" + counts + " ; " + chosen.size() + " poses ; sans vue de face : " + unseen.size() + " " + unseen);
        assertTrue(!sud.isEmpty() && !tours.isEmpty() && !courtines.isEmpty(), "R8 : il manque une famille de bannieres vues de face :" + counts);
        assertTrue(chosen.size() >= 14, "R8 : seulement " + chosen.size() + " poses");
    }
}
