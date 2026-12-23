package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.CiteScene.Part;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Camera poses for every vendor and every furnished interior (RouteShot format, world coordinates), found in the whole city
 * at once. A vendor pose stands on the side the vendor faces (never behind), sees head and feet alike, and has nothing at
 * all (a post, a candle, a lantern) within reach of the lens; an interior pose is closed in and looks along the longest
 * furnished line of sight. Each pose is also rendered offline (build/cite-shots/vendors/*.png) so it can be judged without
 * the game. Writes build/cite-poses-services.txt, and build/cite-poses-etals.txt for the close-ups of the eight stalls. Run: ./gradlew test --tests "*CiteVendorPoses*"
 */
class CiteVendorPoses
{
    private static final CiteScene SCENE = CiteScene.get();
    private static final int OX = 3000;
    private static final int OFF = -104;
    private static final double EYE = 1.62;
    private static final List<String> MARCHE = List.of("fruitier", "poissonnier", "boucher", "fromager", "boulanger", "maraicher", "volailler", "epicier");
    private static final Set<String> EXTRAS =Set.of("crieur_marche", "colporteur", "passant", "passante", "bourgeois", "ouvrier", "courtisan", "garde_imperial", "pretre", "menestrel");

    private record Pose(String name, double x, double y, double z, double yaw, double pitch, double tx, double ty, double tz, boolean indoor)
    {
        String line()
        {
            return String.format(Locale.ROOT, "%s %.1f %.1f %.1f %.1f %.1f", name, OX + x, y + OFF, z, yaw, pitch);
        }
    }

    private static double yawTo(final double ex, final double ez, final double tx, final double tz)
    {
        return Math.toDegrees(Math.atan2(-(tx - ex), tz - ez));
    }

    private static double pitchTo(final double ex, final double ey, final double ez, final double tx, final double ty, final double tz)
    {
        return Math.toDegrees(Math.atan2(ey - ty, Math.hypot(tx - ex, tz - ez)));
    }

    private static List<Part> near(final double x, final double z, final double r)
    {
        final List<Part> out = new ArrayList<>();
        for (final Part p : SCENE.parts)
        {
            final int[] b = p.bounds();
            if (x + r >= b[0] && x - r <= b[3] && z + r >= b[2] && z - r <= b[5])
            {
                out.add(p);
            }
        }
        return out;
    }

    /** Any block at all, including the ones that do not occlude (candles, lanterns, chains, flowers): what a lens must not touch. */
    private static BlockState any(final List<Part> parts, final int x, final int y, final int z)
    {
        for (final Part p : parts)
        {
            final int[] b = p.bounds();
            if (x < b[0] || x > b[3] || y < b[1] || y > b[4] || z < b[2] || z > b[5] || !p.canvas().drawn(x, y, z))
            {
                continue;
            }
            final BlockState s = p.canvas().get(x, y, z);
            if (!s.isAir())
            {
                return s;
            }
        }
        return null;
    }

    private static double[] dir(final double yaw, final double pitch)
    {
        final double cp = Math.cos(Math.toRadians(pitch));
        return new double[] {-Math.sin(Math.toRadians(yaw)) * cp, -Math.sin(Math.toRadians(pitch)), Math.cos(Math.toRadians(yaw)) * cp};
    }

    /** Nothing within 1 block all round the lens, nor within 2.5 blocks along the viewing fan (the vendor's own cell excepted). */
    private static boolean lensClear(final List<Part> parts, final double ex, final double ey, final double ez, final double yaw, final double pitch,
                                     final double tx, final double tz, final double reach)
    {
        final int ring = reach < 1 ? 0 : 1;
        for (int dx = -ring; dx <= ring; dx++)
        {
            for (int dz = -ring; dz <= ring; dz++)
            {
                for (double h = -0.9; h <= 0.7; h += 0.8)
                {
                    if (any(parts, (int) Math.floor(ex + dx), (int) Math.floor(ey + h), (int) Math.floor(ez + dz)) != null)
                    {
                        return false;
                    }
                }
            }
        }
        for (final double dy : new double[] {-30, -15, 0, 15})
        {
            for (final double dyaw : new double[] {-42, -21, 0, 21, 42})
            {
                final double[] d = dir(yaw + dyaw, pitch + dy / 3);
                for (double t = 0.5; t <= reach; t += 0.5)
                {
                    final int x = (int) Math.floor(ex + d[0] * t);
                    final int y = (int) Math.floor(ey + d[1] * t);
                    final int z = (int) Math.floor(ez + d[2] * t);
                    if (tx >= 0 && x == (int) Math.floor(tx) && z == (int) Math.floor(tz))
                    {
                        continue;
                    }
                    if (any(parts, x, y, z) != null)
                    {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean enclosed(final double ex, final double ey, final double ez)
    {
        boolean roofed = false;
        for (double h = 2; h <= 14 && !roofed; h += 1)
        {
            roofed = SCENE.solid((int) Math.floor(ex), (int) Math.floor(ey + h), (int) Math.floor(ez));
        }
        if (!roofed)
        {
            return false;
        }
        int walls = 0;
        for (int a = 0; a < 8; a++)
        {
            walls += SCENE.rayLength(ex, ey, ez, a * 45 + 10, 0, 26) < 26 ? 1 : 0;
        }
        return walls >= 7;
    }

    private static double[] view(final double ex, final double ey, final double ez, final double yaw, final double pitch)
    {
        final Set<BlockState> seen = new HashSet<>();
        double total = 0;
        int n = 0;
        for (int dy = -1; dy <= 1; dy++)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                final BlockState hit = SCENE.rayHit(ex, ey, ez, yaw + dx * 14, pitch + dy * 14, 16);
                total += hit == null ? 16 : SCENE.rayLength(ex, ey, ez, yaw + dx * 14, pitch + dy * 14, 16);
                if (hit != null)
                {
                    seen.add(hit);
                }
                n++;
            }
        }
        return new double[] {seen.size(), total / n};
    }

    private static List<Pose> vendor(final Marker m, final String label)
    {
        for (int tier = 0; tier < 4; tier++)
        {
            final List<Pose> poses = vendor(m, label, tier);
            if (!poses.isEmpty())
            {
                return poses;
            }
        }
        return new ArrayList<>();
    }

    private static List<Pose> vendor(final Marker m, final String label, final int tier)
    {
        final List<Pose> out = new ArrayList<>();
        final double tx = m.x() + .5;
        final double tz = m.z() + .5;
        final double ty = m.y() + 1.1;
        final Direction f = m.facing();
        final List<Part> around = near(tx, tz, 16);
        for (final double wanted : new double[] {3.6, 7.0})
        {
            double bestScore = -1e9;
            Pose best = null;
            for (int x = (int) tx - 10; x <= tx + 10; x++)
            {
                for (int z = (int) tz - 10; z <= tz + 10; z++)
                {
                    final double d = Math.hypot(x + .5 - tx, z + .5 - tz);
                    if (d < wanted - 1.2 - tier || d > wanted + 1.6 + tier)
                    {
                        continue;
                    }
                    final double front = ((x + .5 - tx) * f.getStepX() + (z + .5 - tz) * f.getStepZ()) / d;
                    if (front < (tier >= 2 ? 0.3 : 0.5))
                    {
                        continue;
                    }
                    for (int y = m.y() - 1; y <= m.y() + 1; y++)
                    {
                        if (!SCENE.solid(x, y - 1, z) || SCENE.solid(x, y, z) || SCENE.solid(x, y + 1, z) || SCENE.solid(x, y + 2, z))
                        {
                            continue;
                        }
                        final double ex = x + .5;
                        final double ez = z + .5;
                        final double ey = y + EYE;
                        if (!(tier == 0 ? SCENE.roomyEye(ex, ey, ez) : !SCENE.solid(x, (int) Math.floor(ey), z) && !SCENE.solid(x, (int) Math.floor(ey) + 1, z))
                          || !SCENE.sees(ex, ey, ez, tx, m.y() + 1.75, tz, 0.9) || !SCENE.sees(ex, ey, ez, tx, m.y() + 1.45, tz, 0.9))
                        {
                            continue;
                        }
                        final double yaw = yawTo(ex, ez, tx, tz);
                        final double pitch = pitchTo(ex, ey, ez, tx, ty, tz);
                        if (!lensClear(around, ex, ey, ez, yaw, pitch, tx, tz, tier == 0 ? 2.5 : tier == 1 ? 1.5 : tier == 2 ? 1.0 : 0.5))
                        {
                            continue;
                        }
                        // Behind the vendor: some depth (a room, a street), not a wall at arm's length
                        final double[] dd = dir(yaw, 0);
                        double behind = 0;
                        for (double t = d + 0.5; t < d + 8 && !SCENE.solid((int) Math.floor(ex + dd[0] * t), (int) Math.floor(ey), (int) Math.floor(ez + dd[2] * t)); t += 0.5)
                        {
                            behind = t - d;
                        }
                        final double[] v = view(ex, ey, ez, yaw, pitch);
                        final double score = -Math.abs(d - wanted) * 1.2 + Math.min(v[0], 10) * 0.3 + Math.min(behind, 6) * 0.25
                          + (Math.abs(1 - front) < 0.2 ? 0.5 : 0) - (y == m.y() ? 0 : 1.0);
                        if (score > bestScore && (out.isEmpty() || Math.hypot(ex - out.get(0).x(), ez - out.get(0).z()) > 2.5))
                        {
                            bestScore = score;
                            best = new Pose(label, ex, ey, ez, yaw, pitch, tx, ty, tz, enclosed(ex, ey, ez));
                        }
                    }
                }
            }
            if (best != null)
            {
                out.add(out.isEmpty() ? best : new Pose(label + "b", best.x(), best.y(), best.z(), best.yaw(), best.pitch(), tx, ty, tz, best.indoor()));
            }
        }
        return out;
    }

    /** Field of view of the stall close-ups: the RouteShot run sets the client to 70° (vanilla default) for them. */
    private static final double CLOSE_FOV_V = 70;
    private static final double CLOSE_FOV_H = Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(CLOSE_FOV_V / 2)) * 16 / 9));

    private static boolean framed(final double ex, final double ey, final double ez, final double yaw, final double pitch, final double px, final double py, final double pz)
    {
        final double dyaw = ((yawTo(ex, ez, px, pz) - yaw) % 360 + 540) % 360 - 180;
        return Math.abs(dyaw) < CLOSE_FOV_H / 2 + 4 && Math.abs(pitchTo(ex, ey, ez, px, py, pz) - pitch) < CLOSE_FOV_V / 2 + 4;
    }

    /**
     * A close-up of one stall of the fountain ring: on the stall's own axis (it faces the fountain, not the vendor's cardinal
     * facing), 3 to 4.6 blocks from the vendor, aimed at the crates on the counter. The whole frame is checked, not a
     * cone: the market's lamp posts stand to the side and a 96° lens caught them. Nothing within 2.3 blocks in frame
     * (the floor aside), no other PNJ in frame within 4.5 blocks nor at all within 1 block (the shoppers stand right
     * in front of the stalls). Returns null when no pose is clean.
     */
    private static Pose stallCloseUp(final Marker m, final String label, final List<double[]> people)
    {
        final double tx = m.x() + .5;
        final double tz = m.z() + .5;
        final double n = Math.hypot(tx, tz);
        final double ux = -tx / n;
        final double uz = -tz / n;
        final List<Part> around = near(tx, tz, 16);
        Pose best = null;
        double bestScore = -1e9;
        for (double a = 3.0; a <= 4.61; a += 0.2)
        {
            for (double b = -1.2; b <= 1.21; b += 0.2)
            {
                final double ex = tx + ux * a - uz * b;
                final double ez = tz + uz * a + ux * b;
                final int x = (int) Math.floor(ex);
                final int z = (int) Math.floor(ez);
                final int y = m.y();
                if (!SCENE.solid(x, y - 1, z) || SCENE.solid(x, y, z) || SCENE.solid(x, y + 1, z) || SCENE.solid(x, y + 2, z))
                {
                    continue;
                }
                final double ey = y + EYE;
                final double yaw = yawTo(ex, ez, tx, tz);
                final double pitch = pitchTo(ex, ey, ez, tx, y + 0.6, tz);
                if (!SCENE.sees(ex, ey, ez, tx, y + 1.6, tz, 0.9))
                {
                    continue;
                }
                boolean clean = true;
                for (int bx = x - 3; bx <= x + 3 && clean; bx++)
                {
                    for (int bz = z - 3; bz <= z + 3 && clean; bz++)
                    {
                        for (int by = y; by <= y + 4 && clean; by++)
                        {
                            if (any(around, bx, by, bz) != null && Math.sqrt(Math.pow(bx + .5 - ex, 2) + Math.pow(by + .5 - ey, 2) + Math.pow(bz + .5 - ez, 2)) < 2.3
                              && framed(ex, ey, ez, yaw, pitch, bx + .5, by + .5, bz + .5))
                            {
                                clean = false;
                            }
                        }
                    }
                }
                for (final double[] p : people)
                {
                    final double d = Math.hypot(p[0] - ex, p[2] - ez);
                    if (Math.hypot(p[0] - tx, p[2] - tz) > 1.5 && (d < 1.0 || d < 4.5 && framed(ex, ey, ez, yaw, pitch, p[0], p[1] + 1, p[2])))
                    {
                        clean = false;
                    }
                }
                final double score = -Math.abs(b) - Math.abs(a - 3.6);
                if (clean && score > bestScore)
                {
                    bestScore = score;
                    best = new Pose(label, ex, ey, ez, yaw, pitch, tx, y + 0.6, tz, false);
                }
            }
        }
        return best;
    }

    /** Inside a building: closed in, lens clear, aimed along the longest furnished sight line (any direction, not at a vendor). */
    private static List<Pose> interior(final Part part, final String label)
    {
        final Element el = part.job().element();
        final int[] b = part.bounds();
        final List<Part> around = near((b[0] + b[3]) / 2.0, (b[2] + b[5]) / 2.0, Math.max(b[3] - b[0], b[5] - b[2]));
        final List<Pose> out = new ArrayList<>();
        for (int round = 0; round < 2; round++)
        {
            double bestScore = -1e9;
            Pose best = null;
            for (int x = b[0]; x <= b[3]; x++)
            {
                for (int z = b[2]; z <= b[5]; z++)
                {
                    if (el != null && !el.shape().contains(x + .5, z + .5))
                    {
                        continue;
                    }
                    for (int y = b[1]; y <= Math.min(b[4], b[1] + 14); y++)
                    {
                        if (!SCENE.solid(x, y - 1, z) || SCENE.solid(x, y, z) || SCENE.solid(x, y + 1, z) || SCENE.solid(x, y + 2, z))
                        {
                            continue;
                        }
                        final double ex = x + .5;
                        final double ez = z + .5;
                        final double ey = y + EYE;
                        if (!SCENE.roomyEye(ex, ey, ez) || !enclosed(ex, ey, ez))
                        {
                            continue;
                        }
                        if (!out.isEmpty() && Math.hypot(ex - out.get(0).x(), ez - out.get(0).z()) < 5)
                        {
                            continue;
                        }
                        for (int a = 0; a < 360; a += 20)
                        {
                            final double pitch = 6;
                            final double[] v = view(ex, ey, ez, a, pitch);
                            if (v[1] < 5 || v[0] < 5 || !lensClear(around, ex, ey, ez, a, pitch, -1, -1, 2.5))
                            {
                                continue;
                            }
                            final double score = Math.min(v[0], 14) * 0.35 + Math.min(v[1], 11) * 0.5;
                            if (score > bestScore)
                            {
                                bestScore = score;
                                best = new Pose(label, ex, ey, ez, a, pitch, ex - Math.sin(Math.toRadians(a)) * 6, ey, ez + Math.cos(Math.toRadians(a)) * 6, true);
                            }
                        }
                    }
                }
            }
            if (best == null)
            {
                break;
            }
            out.add(round == 0 ? best : new Pose(label + "b", best.x(), best.y(), best.z(), best.yaw(), best.pitch(), best.tx(), best.ty(), best.tz(), true));
        }
        return out;
    }

    private static void render(final Pose p, final File file)
    {
        final int w = 256;
        final int h = 144;
        final List<Part> around = near(p.x(), p.z(), 34);
        final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        final double tanV = Math.tan(Math.toRadians(35));
        final double tanH = tanV * w / h;
        final double cy = Math.cos(Math.toRadians(p.yaw()));
        final double sy = Math.sin(Math.toRadians(p.yaw()));
        final double cp = Math.cos(Math.toRadians(p.pitch()));
        final double sp = Math.sin(Math.toRadians(p.pitch()));
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < h; j++)
            {
                final double u = ((i + .5) / w * 2 - 1) * tanH;
                final double v = (1 - (j + .5) / h * 2) * tanV;
                final double dx = -sy * cp + -cy * u - sy * sp * v;
                final double dy = -sp + cp * v;
                final double dz = cy * cp + -sy * u + cy * sp * v;
                final double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                int color = 0x9CC4E8;
                for (double t = 0.2; t < 40; t += 0.15)
                {
                    final int x = (int) Math.floor(p.x() + dx / len * t);
                    final int y = (int) Math.floor(p.y() + dy / len * t);
                    final int z = (int) Math.floor(p.z() + dz / len * t);
                    BlockState s = any(around, x, y, z);
                    if (s == null)
                    {
                        s = SCENE.solidState(x, y, z);
                    }
                    if (s != null)
                    {
                        final int c = CiteShots.color(s);
                        color = CiteShots.shade(c >= 0 ? c : 0x888888, 1.0 - Math.min(t, 30) / 90.0);
                        break;
                    }
                }
                img.setRGB(i, j, color);
            }
        }
        CiteShots.write(img, file);
    }

    @Test
    void find() throws IOException
    {
        final List<String> problems = new ArrayList<>();
        final List<String> lines = new ArrayList<>();
        final List<Pose> all = new ArrayList<>();
        final File dir = CiteShots.folder("vendors");
        int vendorNo = 0;
        int interiorNo = 0;
        final Set<String> posed = new HashSet<>();
        for (final Part part : SCENE.parts)
        {
            final String n = part.job().name().replace('/', '_');
            boolean hasVendor = false;
            for (final Marker m : part.canvas().markers())
            {
                if (m.kind() != Marker.Kind.PNJ)
                {
                    continue;
                }
                hasVendor = true;
                final String id = m.id().replaceAll("[^A-Za-z0-9_]", "_");
                final List<Pose> poses = vendor(m, String.format(Locale.ROOT, "V%02d_%s", vendorNo++, id));
                if (poses.isEmpty() && !EXTRAS.contains(m.id()))
                {
                    problems.add(n + " / " + m.id() + " : aucune pose possible devant le PNJ");
                }
                if (!poses.isEmpty())
                {
                    posed.add(m.id());
                }
                all.addAll(poses);
            }
            final String low = n.toLowerCase(Locale.ROOT);
            if (hasVendor && part.job().element() != null && !low.contains("colporteur") && !low.contains("kiosque"))
            {
                all.addAll(interior(part, String.format(Locale.ROOT, "I%02d_%s", interiorNo++, n)));
            }
        }
        for (final Pose p : all)
        {
            lines.add(p.line());
            render(p, new File(dir, p.name() + ".png"));
            if (SCENE.solid((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())))
            {
                problems.add(p.name() + " : camera dans un bloc");
            }
            if (p.name().startsWith("V") && !SCENE.sees(p.x(), p.y(), p.z(), p.tx(), p.ty() + 0.4, p.tz(), 0.9))
            {
                problems.add(p.name() + " : PNJ masque");
            }
        }
        File build = new File(java.net.URLDecoder.decode(CiteVendorPoses.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        Files.writeString(new File(build, "cite-poses-services.txt").toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        lines.forEach(System.out::println);
        // The close-ups of the eight stalls, at 70° (docs/oneshot/cite-b2a-poses.txt, etal_*)
        final List<double[]> people = new ArrayList<>();
        final List<Marker> stallVendors = new ArrayList<>();
        for (final Part part : SCENE.parts)
        {
            for (final Marker m : part.canvas().markers())
            {
                if (m.kind() == Marker.Kind.PNJ)
                {
                    people.add(new double[] {m.x() + .5, m.y(), m.z() + .5});
                    if (MARCHE.contains(m.id()))
                    {
                        stallVendors.add(m);
                    }
                }
            }
        }
        final List<String> close = new ArrayList<>();
        for (final Marker m : stallVendors)
        {
            final Pose p = stallCloseUp(m, "etal_" + m.id(), people);
            if (p == null)
            {
                problems.add(m.id() + " : aucun gros plan dégagé devant son étal");
                continue;
            }
            close.add(p.line());
            render(p, new File(dir, p.name() + ".png"));
        }
        Files.writeString(new File(build, "cite-poses-etals.txt").toPath(), String.join("\n", close) + "\n", StandardCharsets.UTF_8);
        close.forEach(System.out::println);
        // The eight stalls around the fountain: one close-up each (fiche B2a, point 9)
        for (final String id : MARCHE)
        {
            if (!posed.contains(id))
            {
                problems.add(id + " : aucune pose devant le marchand de son étal");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(vendorNo >= 15, "Il manque des PNJ : " + vendorNo);
    }

    /** The banker only opens the account from a wicket within 6 blocks (Banquier.REACH): each banker must stand next to one, so the PNJ-to-screen link holds in the built city. */
    @Test
    void bankerHasAWicketInReach()
    {
        int bankers = 0;
        final List<String> problems = new ArrayList<>();
        for (final Part part : SCENE.parts)
        {
            for (final Marker m : part.canvas().markers())
            {
                if (m.kind() != Marker.Kind.PNJ || !m.id().equals("banquier"))
                {
                    continue;
                }
                bankers++;
                double best = Double.MAX_VALUE;
                for (final Marker w : part.canvas().markers())
                {
                    if (w.kind() == Marker.Kind.COMPTOIR && w.id().endsWith("guichet_imperial") && Math.abs(w.y() - m.y()) <= 2)
                    {
                        best = Math.min(best, Math.hypot(w.x() - m.x(), w.z() - m.z()));
                    }
                }
                if (best > 5)
                {
                    best = Double.MAX_VALUE;
                }
                if (best == Double.MAX_VALUE)
                {
                    problems.add("banquier en " + m.x() + "," + m.y() + "," + m.z() + " : aucun guichet_imperial a portee");
                }
            }
        }
        assertTrue(bankers >= 1, "Aucun banquier dans la cite");
        assertTrue(problems.isEmpty(), String.join(", ", problems));
    }
}
