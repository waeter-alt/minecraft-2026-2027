package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CiteClearance;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.SceneWalker.Cell;
import fr.kodistan.interregne.cite.build.SceneWalker.Walk;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Mats;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ways of the logical plan, walked on the whole city in memory ({@link CiteScene}) with a player's rules
 * ({@link SceneWalker}): nothing stands on a path, a square, a forecourt or a landing; every declared bridge carries a deck
 * over its water; one can walk from the south gate to the palace door. Conception B1 §4.
 */
class CitePathsTest
{
    /** How far up and down a column the walking floor is looked for, from the terrain's ground. */
    private static final int BELOW = 6;
    private static final int ABOVE = 8;

    /** Buildings own their footprint: a path that ends at a door reaches into the wall, the door test covers it. */
    private static final Set<String> OWN_FOOTPRINT = Set.of("batiment", "maisons");

    /**
     * Every reserved cell (conception §1.3) that is on the way itself (a path's band without its rounded ends, which only
     * keep the approaches free and reach into canals and basins, a square, a forecourt, a landing, a bridge's deck) is clear: a body stands on it at most a block above the lowest of its reserved
     * neighbours (a lamp post, a trunk, a pillar or a planter lift it higher, or leave no room at all), and never on top of
     * leaves, a hedge, a log, a wall, a fence, a pot or a lantern. The decoration net refused nothing: every free pass asked
     * the mask itself.
     */
    @Test
    void pathsClear() throws IOException
    {
        final CiteScene scene = CiteScene.get();
        final CiteClearance mask = scene.plan.clearance();
        final SceneWalker walker = new SceneWalker(scene);
        final List<Element> owners = scene.plan.elements.stream()
          .filter(e -> OWN_FOOTPRINT.contains(e.kind()) && (scene.plan.circulation == null || !scene.plan.circulation.walkable.contains(e.id())))
          .toList();
        final int w = CiteClearance.MAX_X - CiteClearance.MIN_X + 1;
        final int d = CiteClearance.MAX_Z - CiteClearance.MIN_Z + 1;
        final double[][] heights = new double[w][d];
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < d; k++)
            {
                final int x = CiteClearance.MIN_X + i;
                final int z = CiteClearance.MIN_Z + k;
                heights[i][k] = mask.reserved(x, z) && walkway(scene.plan, x, z) && !owned(owners, x, z) ? height(scene, walker, x, z) : Double.NaN;
            }
        }
        final List<String> problems = new ArrayList<>();
        int checked = 0;
        for (int i = 0; i < w; i++)
        {
            for (int k = 0; k < d; k++)
            {
                final double h = heights[i][k];
                if (Double.isNaN(h))
                {
                    continue;
                }
                final int x = CiteClearance.MIN_X + i;
                final int z = CiteClearance.MIN_Z + k;
                checked++;
                double low = h;
                for (int di = -1; di <= 1; di++)
                {
                    for (int dk = -1; dk <= 1; dk++)
                    {
                        final int ni = i + di;
                        final int nk = k + dk;
                        if (ni >= 0 && nk >= 0 && ni < w && nk < d && !Double.isNaN(heights[ni][nk]))
                        {
                            low = Math.min(low, heights[ni][nk]);
                        }
                    }
                }
                final int g = scene.terrain.ground(x, z);
                if (h == Double.MAX_VALUE)
                {
                    problems.add(where(mask, x, z) + ": nowhere to stand (" + blocking(scene, x, g + 1, z) + "; ground " + g + ", column " + column(scene, x, g, z) + ")");
                    continue;
                }
                final int feet = (int) Math.floor(h);
                final int onY = walker.collision(x, feet, z) > 0 ? feet : feet - 1;
                final BlockState on = scene.drawnState(x, onY, z);
                if (h - low > 1 + 1e-9)
                {
                    problems.add(where(mask, x, z) + ": stands " + fmt(h - low) + " above its neighbours, on " + name(on) + who(scene, x, onY, z));
                }
                else if (decoration(on))
                {
                    problems.add(where(mask, x, z) + ": stands on " + name(on) + who(scene, x, onY, z));
                }
            }
        }
        assertTrue(checked > 0, "no reserved cell: the logical plan is not applied");
        Files.writeString(new File(CiteShots.folder(""), "chemins-bloques.txt").toPath(), "refused=" + mask.refused() + " blocked=" + problems.size() + " checked=" + checked
          + "\n" + String.join("\n", mask.refusedSamples()) + "\n" + String.join("\n", problems) + "\n", StandardCharsets.UTF_8);
        assertTrue(mask.refused() == 0 && problems.isEmpty(), "the decoration net refused " + mask.refused() + " blocks on the paths:\n  "
          + String.join("\n  ", mask.refusedSamples()) + "\n" + problems.size() + " of " + checked + " reserved cells are blocked (all in build/cite-shots/chemins-bloques.txt):\n  "
          + String.join("\n  ", problems.subList(0, Math.min(80, problems.size()))));
    }

    /** Every water cell under a declared bridge's deck has the deck a body can stand on above the water. */
    @Test
    void bridgesAtCrossings()
    {
        final CiteScene scene = CiteScene.get();
        assertNotNull(scene.plan.circulation, "no logical plan");
        final SceneWalker walker = new SceneWalker(scene);
        final List<String> problems = new ArrayList<>();
        for (final Zone bridge : scene.plan.circulation.bridges)
        {
            final double[] b = bounds(bridge);
            int wet = 0;
            for (int x = (int) Math.floor(b[0]) - 1; x <= (int) Math.ceil(b[2]) + 1; x++)
            {
                for (int z = (int) Math.floor(b[1]) - 1; z <= (int) Math.ceil(b[3]) + 1; z++)
                {
                    if (!underDeck(bridge, x, z))
                    {
                        continue;
                    }
                    final int g = scene.terrain.ground(x, z);
                    int water = Integer.MIN_VALUE;
                    for (int y = g - BELOW; y <= g + 4; y++)
                    {
                        if (scene.fluid(x, y, z))
                        {
                            water = y;
                        }
                    }
                    if (water == Integer.MIN_VALUE)
                    {
                        continue;
                    }
                    wet++;
                    boolean deck = false;
                    for (int y = water + 1; y <= water + ABOVE && !deck; y++)
                    {
                        deck = walker.standable(x, y, z);
                    }
                    if (!deck)
                    {
                        problems.add(bridge.id() + ": water at " + x + " " + water + " " + z + " and no deck over it");
                    }
                }
            }
            if (wet == 0)
            {
                System.out.println("[bridgesAtCrossings] " + bridge.id() + ": no water under it");
            }
        }
        assertTrue(problems.isEmpty(), problems.size() + " water cells of bridges have no deck:\n  " + String.join("\n  ", problems.subList(0, Math.min(60, problems.size()))));
    }

    /**
     * From the middle of the south gate (0, 138) to the palace door (0, -190), on foot: the axis, the fountain, the crescent,
     * a flight, an arm and the avenue. The way found is drawn in build/cite-shots/marche-sud-palais.png, in red.
     */
    @Test
    void southGateToPalace() throws IOException
    {
        final CiteScene scene = CiteScene.get();
        final SceneWalker walker = new SceneWalker(scene);
        final Cell start = walker.stand(0, 138, scene.terrain.ground(0, 138) + 1, ABOVE);
        assertNotNull(start, "nowhere to stand in the south gate at (0, 138)");
        final Walk walk = walker.walk(start, (x, y, z) -> Math.abs(x) <= 2 && Math.abs(z + 190) <= 1, 3000, 3_000_000);
        final File out = new File(CiteShots.folder(""), "marche-sud-palais.png");
        draw(scene, walk, out);
        assertTrue(walk.found(), "no way on foot from the south gate to the palace door (" + walk.explored() + " cells explored), see " + out);
        Files.writeString(new File(CiteShots.folder(""), "marche-sud-palais.txt").toPath(),
          "steps=" + walk.steps() + " explored=" + walk.explored() + " from=" + start + " to=" + walk.path().get(walk.path().size() - 1) + "\n", StandardCharsets.UTF_8);
    }

    /** Street lamps the "lampadaires_rues" pass sets, written to build/cite-shots/lampadaires.txt (before/after the mask). */
    @Test
    void lampCount() throws IOException
    {
        final CitePlan plan = CitePlan.load();
        final CiteTerrain terrain = new CiteTerrain(plan);
        int lamps = 0;
        for (final Job job : CiteRegistry.get().allJobs(plan))
        {
            if (job.structure().id().equals(Lampadaires.ID))
            {
                final MemoryCanvas canvas = job.build(plan, terrain);
                final BlockState lantern = Mats.LANTERNE_RUE.get();
                final int[] count = {0};
                canvas.forEach((x, y, z, s) -> {
                    if (s == lantern)
                    {
                        count[0]++;
                    }
                });
                lamps += count[0];
            }
        }
        Files.writeString(new File(CiteShots.folder(""), "lampadaires.txt").toPath(), "lampadaires_rues=" + lamps + "\n", StandardCharsets.UTF_8);
        assertTrue(lamps > 0, "no street lamp at all");
    }

    // ───────────────────────────────────────────────── helpers

    /**
     * Where a body stands on this column: the lowest standable feet cell near the ground, plus what lifts the body in it
     * (a slab, a fence below), or MAX_VALUE when there is none.
     */
    private static double height(final CiteScene scene, final SceneWalker walker, final int x, final int z)
    {
        final int g = scene.terrain.ground(x, z);
        for (int y = g - BELOW; y <= g + ABOVE; y++)
        {
            if (walker.standable(x, y, z))
            {
                return y + walker.floor(x, y, z);
            }
        }
        return Double.MAX_VALUE;
    }

    /**
     * Whether a cell is under a bridge's deck: its rectangle, or its band along the line without the rounded ends (a deck
     * stops square at its banks; the mask's rounded ends only keep the approaches free).
     */
    private static boolean underDeck(final Zone bridge, final int x, final int z)
    {
        if (bridge.shape() != null || bridge.line() == null)
        {
            return bridge.containsBlock(x, z);
        }
        return band(bridge.line(), bridge.width(), x, z);
    }

    /** Whether a cell is on the way the plan draws: a path's band or a zone, without the rounded ends of a line. */
    private static boolean walkway(final CitePlan plan, final int x, final int z)
    {
        if (plan.circulation == null)
        {
            return false;
        }
        for (final CiteCirculation.Path path : plan.circulation.paths)
        {
            if (band(path.line(), path.width(), x, z))
            {
                return true;
            }
        }
        for (final List<Zone> zones : List.of(plan.circulation.squares, plan.circulation.cleared, plan.circulation.bridges))
        {
            for (final Zone zone : zones)
            {
                if (zone.drawn() && underDeck(zone, x, z))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** Within {@code width / 2} of a segment of the line, measured square to it (no rounded ends). */
    private static boolean band(final double[][] l, final double width, final int x, final int z)
    {
        final double cx = x + 0.5;
        final double cz = z + 0.5;
        for (int i = 0; i + 1 < l.length; i++)
        {
            final double dx = l[i + 1][0] - l[i][0];
            final double dz = l[i + 1][1] - l[i][1];
            final double len2 = dx * dx + dz * dz;
            if (len2 == 0)
            {
                continue;
            }
            final double t = ((cx - l[i][0]) * dx + (cz - l[i][1]) * dz) / len2;
            if (t >= 0 && t <= 1 && Math.hypot(cx - (l[i][0] + t * dx), cz - (l[i][1] + t * dz)) <= width / 2)
            {
                return true;
            }
        }
        return false;
    }

    private static boolean owned(final List<Element> owners, final int x, final int z)
    {
        for (final Element e : owners)
        {
            if (e.shape().containsBlock(x, z))
            {
                return true;
            }
        }
        return false;
    }

    /** Furniture and greenery: standing on it means it is on the way. */
    private static boolean decoration(final BlockState s)
    {
        if (s == null)
        {
            return false;
        }
        final Block b = s.getBlock();
        final String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
        return b instanceof LeavesBlock || b instanceof WallBlock || b instanceof FenceBlock || b instanceof FlowerPotBlock || b instanceof DecoratedPotBlock
          || b instanceof LanternBlock || n.endsWith("_log") || n.endsWith("_wood") || n.equals("haie") || n.equals("pot_geant") || n.equals("lanterne_rue")
          || n.equals("borne") || n.equals("jardiniere");
    }

    private static String where(final CiteClearance mask, final int x, final int z)
    {
        return x + " " + z + " (" + mask.kind(x, z) + ")";
    }

    private static String blocking(final CiteScene scene, final int x, final int y, final int z)
    {
        for (int dy = 0; dy <= 2; dy++)
        {
            final BlockState s = scene.drawnState(x, y + dy, z);
            if (s != null && !s.isAir())
            {
                return name(s) + " at y " + (y + dy);
            }
        }
        return scene.fluid(x, y, z) ? "water" : "terrain";
    }

    /** Which jobs drew a block that is not air here, for the message: " [job, job]", or "" when only the terrain is there. */
    private static String who(final CiteScene scene, final int x, final int y, final int z)
    {
        final List<String> jobs = new ArrayList<>();
        for (final CiteScene.Part p : scene.parts)
        {
            if (p.canvas().drawn(x, y, z) && !p.canvas().get(x, y, z).isAir())
            {
                jobs.add(p.job().name());
            }
        }
        return jobs.isEmpty() ? "" : " " + jobs;
    }

    /** What is drawn from three below to three above the ground: a name, "air", or "." where nothing is drawn. */
    private static String column(final CiteScene scene, final int x, final int g, final int z)
    {
        final List<String> out = new ArrayList<>();
        for (int y = g - 3; y <= g + 3; y++)
        {
            final BlockState s = scene.drawnState(x, y, z);
            out.add(s == null ? "." : s.isAir() ? "air" : name(s));
        }
        return String.join(" ", out);
    }

    private static String name(final BlockState s)
    {
        return s == null ? "terrain" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    private static String fmt(final double d)
    {
        return String.format(java.util.Locale.ROOT, "%.2f", d);
    }

    private static double[] bounds(final Zone z)
    {
        if (z.shape() != null)
        {
            return z.shape().bounds();
        }
        final double r = z.width() / 2;
        final double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (final double[] p : z.line())
        {
            b[0] = Math.min(b[0], p[0] - r);
            b[1] = Math.min(b[1], p[1] - r);
            b[2] = Math.max(b[2], p[0] + r);
            b[3] = Math.max(b[3], p[1] + r);
        }
        return b;
    }

    /** Sky view of the walk: reserved cells grey, water blue, the rest green, the way in red, start and goal marked. */
    private static void draw(final CiteScene scene, final Walk walk, final File out) throws IOException
    {
        final int x0 = -130;
        final int x1 = 130;
        final int z0 = -200;
        final int z1 = 150;
        final int scale = 3;
        final BufferedImage img = new BufferedImage((x1 - x0 + 1) * scale, (z1 - z0 + 1) * scale, BufferedImage.TYPE_INT_RGB);
        final CiteClearance mask = scene.plan.clearance();
        for (int x = x0; x <= x1; x++)
        {
            for (int z = z0; z <= z1; z++)
            {
                final int g = scene.terrain.ground(x, z);
                int rgb = mask.reserved(x, z) ? 0xB8B0A0 : 0x5E8C46;
                for (int y = g - 3; y <= g + 1; y++)
                {
                    if (scene.fluid(x, y, z))
                    {
                        rgb = 0x3F76E4;
                    }
                }
                if (scene.collision(x, g + 1, z) >= 1 && scene.collision(x, g + 2, z) >= 1)
                {
                    rgb = 0x4A4038;
                }
                fill(img, x - x0, z - z0, scale, rgb);
            }
        }
        for (final Cell c : walk.path())
        {
            if (c.x() >= x0 && c.x() <= x1 && c.z() >= z0 && c.z() <= z1)
            {
                fill(img, c.x() - x0, c.z() - z0, scale, 0xE02020);
            }
        }
        fill(img, -x0, 138 - z0, scale, 0xFFFF00);
        fill(img, -x0, -190 - z0, scale, 0xFFFF00);
        ImageIO.write(img, "png", out);
    }

    private static void fill(final BufferedImage img, final int i, final int k, final int scale, final int rgb)
    {
        for (int a = 0; a < scale; a++)
        {
            for (int b = 0; b < scale; b++)
            {
                final int px = i * scale + a;
                final int py = k * scale + b;
                if (px >= 0 && py >= 0 && px < img.getWidth() && py < img.getHeight())
                {
                    img.setRGB(px, py, rgb);
                }
            }
        }
    }
}
