package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CitePlan.Geo;
import fr.kodistan.interregne.cite.build.CiteScene.Part;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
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
 * Camera poses for the in-game captures (RouteShot format, world coordinates, fountain at 3000 -26 0), all searched in the
 * whole city at once ({@link CiteScene}: every building, rampart, tower and the terrain), so that no pose can end up inside
 * a wall or on the wrong side of one:
 * <ul>
 *   <li>indoor targets (bank, auction house, casino): the camera stands inside the building, on the vendor's floor, roofed
 *   and walled in, with the vendor in sight and a furnished view, not a stone corridor; two poses each, one close and one
 *   across the room;</li>
 *   <li>the decorative corners (and the statue, bandstand, belvedere): two poses in the open air, far enough apart in
 *   angle, with the whole plot in sight.</li>
 * </ul>
 * Every pose is checked again once written. Writes build/cite-poses.txt and build/cite-shots/coins/poses-coins.txt, plus poses-coins-nuit.txt (the corners at midnight, time 18000).
 * Run: ./gradlew test --tests "*CitePoses*"
 */
class CitePoses
{
    private static final CiteScene SCENE = CiteScene.get();
    private static final CitePlan PLAN = SCENE.plan;
    private static final int OX = 3000;
    private static final int OFF = -104;
    private static final double EYE = 1.62;

    private static final Set<String> CORNERS = Set.of("jardin_francais", "verger", "bassin_nenuphars", "grand_arbre_lanternes", "tonnelle_fleurie",
      "belvedere", "statue_empereur", "cimetiere_du_clocher", "kiosque_musique", "puits_place", "cour_linge", "pigeonnier", "sud_arbre_violet", "sud_puits_voeux");
    private static final String EXEMPT = "arbre_du_mage";

    private record Pose(String name, double x, double y, double z, double yaw, double pitch, double tx, double ty, double tz, boolean indoor)
    {
        String night()
        {
            return line().replaceFirst("^90_coin", "91_nuit") + " 18000";
        }

        String line()
        {
            return String.format(Locale.ROOT, "%s %.1f %.1f %.1f %.1f %.1f", name, OX + x, y + OFF, z, yaw, pitch);
        }

        Pose named(final String other)
        {
            return new Pose(other, x, y, z, yaw, pitch, tx, ty, tz, indoor);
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

    /** Closed in: roofed above the head and a wall within reach in at least 7 of 8 horizontal directions. */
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

    /** How furnished the view is: distinct blocks met in a 5x3 fan of rays, and the mean free length. {distinct, meanLength}. */
    private static double[] view(final double ex, final double ey, final double ez, final double yaw, final double pitch)
    {
        final Set<BlockState> seen = new HashSet<>();
        double total = 0;
        int n = 0;
        for (int dy = -1; dy <= 1; dy++)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                final double ya = yaw + dx * 14;
                final double pa = pitch + dy * 14;
                final BlockState hit = SCENE.rayHit(ex, ey, ez, ya, pa, 16);
                total += hit == null ? 16 : SCENE.rayLength(ex, ey, ez, ya, pa, 16);
                if (hit != null)
                {
                    seen.add(hit);
                }
                n++;
            }
        }
        return new double[] {seen.size(), total / n};
    }

    private static List<Pose> indoor(final Part part, final Marker m, final String label)
    {
        final List<Pose> out = new ArrayList<>();
        final double tx = m.x() + .5;
        final double ty = m.y() + 1.7;
        final double tz = m.z() + .5;
        final Element el = part.job().element();
        for (final double wanted : new double[] {4.0, 8.5})
        {
            double bestScore = -1e9;
            Pose best = null;
            for (int x = (int) tx - 14; x <= tx + 14; x++)
            {
                for (int z = (int) tz - 14; z <= tz + 14; z++)
                {
                    final double d = Math.hypot(x + .5 - tx, z + .5 - tz);
                    if (d < wanted - 2 || d > wanted + 2.5 || (el != null && !el.shape().contains(x + .5, z + .5)))
                    {
                        continue;
                    }
                    for (int y = m.y() - 1; y <= m.y() + 1; y++)
                    {
                        if (!SCENE.solid(x, y - 1, z) || SCENE.solid(x, y, z) || SCENE.solid(x, y + 1, z) || SCENE.solid(x, y + 2, z))
                        {
                            continue;
                        }
                        final double ey = y + EYE;
                        final double ex = x + .5;
                        final double ez = z + .5;
                        if (!SCENE.roomyEye(ex, ey, ez) || !enclosed(ex, ey, ez) || !SCENE.sees(ex, ey, ez, tx, ty, tz))
                        {
                            continue;
                        }
                        final double yaw = yawTo(ex, ez, tx, tz);
                        final double pitch = pitchTo(ex, ey, ez, tx, ty, tz);
                        final double[] v = view(ex, ey, ez, yaw, pitch);
                        if (v[1] < 4.5 || v[0] < 4)
                        {
                            continue;
                        }
                        // The side the vendor faces is where customers stand
                        final Direction f = m.facing();
                        final double front = (x + .5 - tx) * f.getStepX() + (z + .5 - tz) * f.getStepZ();
                        final double score = -Math.abs(d - wanted) + Math.min(v[0], 12) * 0.35 + Math.min(v[1], 10) * 0.2 + (front > 0 ? 1.5 : 0) - (y == m.y() ? 0 : 1.2);
                        if (score > bestScore && (out.isEmpty() || Math.hypot(ex - out.get(0).x(), ez - out.get(0).z()) > 4.5))
                        {
                            bestScore = score;
                            best = new Pose(label, ex, ey, ez, yaw, pitch, tx, ty, tz, true);
                        }
                    }
                }
            }
            if (best != null)
            {
                out.add(out.isEmpty() ? best : best.named(label + "b"));
            }
        }
        return out;
    }

    private static double angleGap(final double cx, final double cz, final double ex, final double ez, final Pose other)
    {
        final double a = Math.atan2(ez - cz, ex - cx);
        final double o = Math.atan2(other.z() - cz, other.x() - cx);
        final double d = Math.abs(Math.toDegrees(a - o)) % 360;
        return d > 180 ? 360 - d : d;
    }

    private static List<Pose> outdoor(final Part part)
    {
        final int[] b = part.bounds();
        final double cx = (b[0] + b[3]) / 2.0 + .5;
        final double cz = (b[2] + b[5]) / 2.0 + .5;
        final double span = Math.max(b[3] - b[0], b[5] - b[2]);
        final int g = SCENE.terrain.ground((int) cx, (int) cz);
        // Aim at what the eye meets first from above: the top of the structure at its centre (a roof hides what is under it)
        double top = b[1] + (b[4] - b[1]) * 0.55;
        for (int y = b[4]; y >= b[1]; y--)
        {
            if (part.canvas().drawn((int) cx, y, (int) cz) && SCENE.solid((int) cx, y, (int) cz))
            {
                top = y + 0.5;
                break;
            }
        }
        final double ty = Math.max(g + 2, Math.min(g + 9, top));
        final double[][] aims = {{cx, ty, cz}, {cx - span / 4, g + 2.5, cz - span / 4}, {cx + span / 4, g + 2.5, cz - span / 4}, {cx - span / 4, g + 2.5, cz + span / 4},
          {cx + span / 4, g + 2.5, cz + span / 4}};
        final List<Pose> out = new ArrayList<>();
        // Strict first; a plot squeezed against a rampart gets a wider search and fewer corners in sight, never a pose in a wall
        for (int tier = 0; tier < 4; tier++)
        {
            final boolean insideCity = tier % 2 == 0;
            final boolean relaxed = tier >= 2;
            out.clear();
            for (int pass = 0; pass < 2; pass++)
            {
                double bestScore = -1e9;
                Pose best = null;
                for (double r = span / 2 + 5; r <= span / 2 + (relaxed ? 38 : 24); r += 2)
                {
                    for (int a = 0; a < 360; a += 10)
                    {
                        final double ex = cx + Math.cos(Math.toRadians(a)) * r;
                        final double ez = cz + Math.sin(Math.toRadians(a)) * r;
                        if (insideCity && !Geo.inside(PLAN.hexagon, ex, ez))
                        {
                            continue;
                        }
                        if (!out.isEmpty() && angleGap(cx, cz, ex, ez, out.get(0)) < (relaxed ? 40 : 55))
                        {
                            continue;
                        }
                        final int eg = SCENE.terrain.ground((int) Math.floor(ex), (int) Math.floor(ez));
                        for (final double h : relaxed ? new double[] {5, 7, 10, 14, 19, 25} : new double[] {7, 10, 14, 19})
                        {
                            final double ey = eg + h;
                            if (!SCENE.roomyEye(ex, ey, ez))
                            {
                                continue;
                            }
                            int seen = 0;
                            for (final double[] t : aims)
                            {
                                seen += SCENE.sees(ex, ey, ez, t[0], t[1], t[2], 2.5) ? 1 : 0;
                            }
                            if (!SCENE.sees(ex, ey, ez, cx, ty, cz, 2.5) || seen < (relaxed ? 2 : 4))
                            {
                                continue;
                            }
                            final double pitch = pitchTo(ex, ey, ez, cx, ty, cz);
                            if (pitch < (relaxed ? 4 : 8) || pitch > (relaxed ? 65 : 55))
                            {
                                continue;
                            }
                            final double score = -Math.abs(r - (span / 2 + 11)) * 0.4 - Math.abs(pitch - 24) * 0.15 + seen * 0.2;
                            if (score > bestScore)
                            {
                                bestScore = score;
                                best = new Pose("", ex, ey, ez, yawTo(ex, ez, cx, cz), pitch, cx, ty, cz, false);
                            }
                        }
                    }
                }
                if (best == null)
                {
                    break;
                }
                out.add(best);
            }
            if (out.size() >= 2)
            {
                break;
            }
        }
        return out;
    }

    /** A horizontal slice at the eye height of a building, solid in dark grey, with the poses (red, with their look) and the vendor (blue). */
    private static void slice(final Part part, final List<Pose> poses, final Marker vendor, final String name) throws IOException
    {
        final int[] b = part.bounds();
        final int sc = 14;
        final int x0 = b[0] - 3;
        final int z0 = b[2] - 3;
        final int w = b[3] - b[0] + 7;
        final int h = b[5] - b[2] + 7;
        final int y = (int) Math.floor(poses.get(0).y());
        final BufferedImage img = new BufferedImage(w * sc, h * sc, BufferedImage.TYPE_INT_RGB);
        final Graphics2D g = img.createGraphics();
        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < h; j++)
            {
                final BlockState s = SCENE.solidState(x0 + i, y, z0 + j);
                final boolean low = SCENE.solid(x0 + i, y - 1, z0 + j);
                g.setColor(s != null ? new Color(60, 60, 70) : low ? new Color(225, 215, 190) : new Color(150, 190, 230));
                g.fillRect(i * sc, j * sc, sc, sc);
            }
        }
        g.setColor(Color.BLUE);
        g.fillOval((vendor.x() - x0) * sc, (vendor.z() - z0) * sc, sc, sc);
        for (final Pose p : poses)
        {
            g.setColor(Color.RED);
            final int cx = (int) ((p.x() - x0) * sc);
            final int cz = (int) ((p.z() - z0) * sc);
            g.fillOval(cx - 5, cz - 5, 10, 10);
            g.drawLine(cx, cz, (int) (cx - Math.sin(Math.toRadians(p.yaw())) * 40), (int) (cz + Math.cos(Math.toRadians(p.yaw())) * 40));
        }
        g.dispose();
        ImageIO.write(img, "png", new File(CiteShots.folder("poses"), name + ".png"));
    }

    @Test
    void find() throws IOException
    {
        final List<String> problems = new ArrayList<>();
        final List<String> indoorLines = new ArrayList<>();
        final List<String> coinLines = new ArrayList<>();
        final List<String> nightLines = new ArrayList<>();
        final List<Pose> all = new ArrayList<>();
        int coin = 0;
        for (final Part part : SCENE.parts)
        {
            if (part.job().name().contains("kiosque") || part.job().name().contains("voeux"))
            {
                System.out.println("DBG " + part.job().name() + " el=" + part.job().element() + " struct=" + part.job().structure().id());
            }
            final String n = part.job().name();
            final Element el = part.job().element();
            final String structure = part.job().structure().id();
            if (el != null && CORNERS.contains(structure) && !el.id().equals(EXEMPT))
            {
                final List<Pose> poses = outdoor(part);
                if (poses.size() < 2)
                {
                    problems.add(n + " : " + poses.size() + " point(s) de vue sur 2");
                    continue;
                }
                final Pose a = poses.get(0).named(String.format(Locale.ROOT, "90_coin_%02d_%s", coin, el.id()));
                final Pose b = poses.get(1).named(String.format(Locale.ROOT, "90_coin_%02db_%s", coin, el.id()));
                coinLines.add(a.line());
                coinLines.add(b.line());
                nightLines.add(a.night());
                all.add(a);
                all.add(b);
                coin++;
                continue;
            }
            final String low = n.toLowerCase(Locale.ROOT);
            if (el == null || !(low.contains("banque") || low.contains("hotel_des_ventes") || low.contains("casino")))
            {
                continue;
            }
            int found = 0;
            for (final Marker m : part.canvas().markers())
            {
                if (m.kind() != Marker.Kind.PNJ || !(m.id().contains("banqu") || m.id().contains("croup") || m.id().contains("commissaire")))
                {
                    continue;
                }
                final List<Pose> poses = indoor(part, m, n.replace('/', '_') + "_" + m.id());
                for (final Pose p : poses)
                {
                    indoorLines.add(p.line());
                    all.add(p);
                }
                if (!poses.isEmpty())
                {
                    slice(part, poses, m, n.replace('/', '_') + "_" + m.id());
                }
                if (poses.size() < 2)
                {
                    problems.add(n + " / " + m.id() + " : " + poses.size() + " pose(s) interieure(s) sur 2");
                }
                found++;
            }
            if (found == 0)
            {
                problems.add(n + " : aucun PNJ a regarder");
            }
        }
        File build = new File(java.net.URLDecoder.decode(CitePoses.class.getProtectionDomain().getCodeSource().getLocation().getPath(), java.nio.charset.StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        Files.writeString(new File(build, "cite-poses.txt").toPath(), String.join("\n", indoorLines) + "\n", StandardCharsets.UTF_8);
        Files.writeString(new File(CiteShots.folder("coins"), "poses-coins.txt").toPath(), String.join("\n", coinLines) + "\n", StandardCharsets.UTF_8);
        Files.writeString(new File(CiteShots.folder("coins"), "poses-coins-nuit.txt").toPath(), String.join("\n", nightLines) + "\n", StandardCharsets.UTF_8);
        indoorLines.forEach(System.out::println);

        for (final Pose p : all)
        {
            if (!SCENE.roomyEye(p.x(), p.y(), p.z()))
            {
                problems.add(p.name() + " : camera dans un bloc");
            }
            if (!SCENE.sees(p.x(), p.y(), p.z(), p.tx(), p.ty(), p.tz(), p.indoor() ? 0.75 : 2.5))
            {
                problems.add(p.name() + " : la cible est masquee");
            }
            if (p.indoor() && !enclosed(p.x(), p.y(), p.z()))
            {
                problems.add(p.name() + " : camera pas a l'interieur");
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(coin >= 14, "Il manque des coins : " + coin);
    }

    /**
     * One street-view pose per shop-front sign: the camera stands out in front of the sign, at eye height on the ground, seeing
     * the sign whole, with no wall or roof in between. Written to build/cite-shots/devantures/poses-devantures.txt.
     */
    @Test
    void devantures() throws IOException
    {
        final List<String> lines = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        final Set<String> done = new HashSet<>();
        for (final Part part : SCENE.parts)
        {
            final List<int[]> signs = new ArrayList<>();
            final List<String> trades = new ArrayList<>();
            part.canvas().forEach((x, y, z, state) -> {
                if (Devanture.isSign(state))
                {
                    signs.add(new int[] {x, y, z, Devanture.facingOf(state).get3DDataValue()});
                    trades.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
                }
            });
            for (int i = 0; i < signs.size(); i++)
            {
                final int[] sg = signs.get(i);
                final Direction out = Direction.from3DDataValue(sg[3]);
                final double tx = sg[0] + .5;
                final double ty = sg[1] + .8;
                final double tz = sg[2] + .5;
                Pose best = null;
                double bestScore = -1e9;
                for (double d = 5; d <= 16; d += 1)
                {
                    for (double side = -6; side <= 6; side += 2)
                    {
                        final double ex = tx + out.getStepX() * d + out.getClockWise().getStepX() * side;
                        final double ez = tz + out.getStepZ() * d + out.getClockWise().getStepZ() * side;
                        int floor = Integer.MIN_VALUE;
                        for (int y = sg[1] + 1; y >= sg[1] - 14; y--)
                        {
                            if (SCENE.solid((int) Math.floor(ex), y - 1, (int) Math.floor(ez)) && !SCENE.solid((int) Math.floor(ex), y, (int) Math.floor(ez))
                              && !SCENE.solid((int) Math.floor(ex), y + 1, (int) Math.floor(ez)))
                            {
                                floor = y;
                                break;
                            }
                        }
                        if (floor == Integer.MIN_VALUE)
                        {
                            continue;
                        }
                        final double ey = floor + EYE;
                        if (!SCENE.roomyEye(ex, ey, ez) || !SCENE.sees(ex, ey, ez, tx, ty, tz, 1.5))
                        {
                            continue;
                        }
                        final double pitch = pitchTo(ex, ey, ez, tx, ty, tz);
                        final double score = -Math.abs(d - 9) * 0.5 - Math.abs(side) * 0.3;
                        if (pitch > -45 && pitch < 15 && score > bestScore)
                        {
                            bestScore = score;
                            best = new Pose("92_devanture_" + trades.get(i).substring("devanture_".length()), ex, ey, ez, yawTo(ex, ez, tx, tz), pitch, tx, ty, tz, false);
                        }
                    }
                }
                if (best == null)
                {
                    problems.add(part.job().name() + " " + trades.get(i) + " : aucune vue de la rue");
                }
                else if (done.add(best.name()))
                {
                    lines.add(best.line());
                }
            }
        }
        Files.writeString(new File(CiteShots.folder("devantures"), "poses-devantures.txt").toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(lines.size() >= 13, "Il manque des devantures : " + lines.size());
    }

    /**
     * Framing of one of Duncan's captures of 2026-12-11 (cite-retouches-2, captures/screen1..10), read by eye: distance from
     * the sign to the camera, horizontally; angle off the façade's normal (positive: the camera stands to the right of the
     * sign for someone facing the façade); eye height above the ground under the camera (he flies in creative on several).
     * {@code emblem}: the emblem the frame falls back on while the sign is not placed (the mage's, a decision left to Duncan).
     */
    private record Cadrage(String batiment, String piece, String emblem, double distance, double angle, double oeil, boolean nuit)
    {
    }

    private static final List<Cadrage> CADRAGES = List.of(
      new Cadrage("bazar", "enseigne_bazar", "bazar", 19, -20, 3.5, false),
      new Cadrage("apothicaire", "enseigne_apothicaire", "apothicaire", 13, 0, 2, false),
      // cite-retouches-3: in the axis of the signboard's new face (Forge), not Duncan's capture 4, which looked at the old one
      new Cadrage("forge", "ecriteau_forge", "forgeron", 10, 0, 4, false),
      new Cadrage("stand_de_tir", "enseigne_stand_tir", "stand_de_tir", 13, 10, 2.5, false),
      new Cadrage("enchanteur", "enseigne_enchanteur", "enchanteur", 18, 0, 5, false),
      new Cadrage("tour_du_mage", "enseigne_mage", "mage", 15, 0, 2, false),
      new Cadrage("armurerie", "enseigne_armurerie", "armurier", 14, 0, 2.5, false),
      new Cadrage("hotel_des_ventes", "enseigne_hotel_ventes", "hotel_des_ventes", 10, 0, EYE, false),
      // cite-retouches-3, capture 5: from the front and close (the door and the ring fill his frame), the eye a little
      // above a player's, since the sign hangs high over the door
      new Cadrage("bijouterie", "enseigne_bijouterie", "joaillier", 7, 0, 3, false),
      new Cadrage("ecuries", "ecriteau_ecuries", "ecuries", 14, -25, 5, false),
      new Cadrage("auberge", "enseigne_pub", "taverne", 16, -20, 8, true));

    /** Where a sign shows: the middle of its front face, and the way it looks. */
    private record Cible(double x, double y, double z, Direction out)
    {
    }

    private static Cible signTarget(final String pieceId)
    {
        final Geant.Piece piece = Geant.piece(pieceId);
        for (final Part part : SCENE.parts)
        {
            final List<net.minecraft.core.BlockPos> cells = new ArrayList<>();
            final Direction[] out = new Direction[1];
            part.canvas().forEach((x, y, z, s) -> {
                if (out[0] == null && s.getBlock() instanceof fr.kodistan.interregne.cite.kit.GeantBlock g && g.piece().equals(pieceId))
                {
                    final Direction f = s.getValue(fr.kodistan.interregne.cite.kit.GeantBlock.FACING);
                    final Geant.Pose pose = Geant.poseOf(piece, new net.minecraft.core.BlockPos(x, y, z), s.getValue(fr.kodistan.interregne.cite.kit.GeantBlock.PART), f);
                    for (final net.minecraft.core.BlockPos m : Geant.volume(piece))
                    {
                        cells.add(pose.monde(m));
                    }
                    out[0] = f;
                }
            });
            if (out[0] != null)
            {
                return faceOf(cells, out[0]);
            }
        }
        return null;
    }

    private static Cible emblemTarget(final String trade)
    {
        for (final Part part : SCENE.parts)
        {
            final List<Cible> found = new ArrayList<>();
            part.canvas().forEach((x, y, z, s) -> {
                if (found.isEmpty() && Devanture.isSign(s)
                  && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().equals("devanture_" + trade))
                {
                    found.add(faceOf(List.of(new net.minecraft.core.BlockPos(x, y, z)), Devanture.facingOf(s)));
                }
            });
            if (!found.isEmpty())
            {
                return found.get(0);
            }
        }
        return null;
    }

    /** The middle of the cells across and up, on the front face of the frontmost ones. */
    private static Cible faceOf(final List<net.minecraft.core.BlockPos> cells, final Direction out)
    {
        double sx = 0;
        double sy = 0;
        double sz = 0;
        int front = Integer.MIN_VALUE;
        for (final net.minecraft.core.BlockPos c : cells)
        {
            sx += c.getX() + .5;
            sy += c.getY() + .5;
            sz += c.getZ() + .5;
            front = Math.max(front, c.getX() * out.getStepX() + c.getZ() * out.getStepZ());
        }
        final int n = cells.size();
        double x = sx / n;
        double z = sz / n;
        // Slide the point along the normal onto the front face, just outside it (front is the coordinate times the step)
        final boolean positive = out.getStepX() + out.getStepZ() > 0;
        final double face = positive ? front + 1.02 : -front - 0.02;
        if (out.getAxis() == Direction.Axis.X)
        {
            x = face;
        }
        else
        {
            z = face;
        }
        return new Cible(x, sy / n, z, out);
    }

    /**
     * One pose per shop sign of cite-retouches-2, framed as in Duncan's capture of that building ({@link #CADRAGES}): the
     * nearest free spot to his distance, angle and eye height that sees the sign's face with nothing in between. The mage's
     * sign is not placed (left to Duncan): its frame aims at the emblem, where the sign would hang. Written to
     * build/cite-shots/enseignes/poses-enseignes.txt (day, time 6000 given by the capture tool), plus the PUB at night in
     * poses-enseignes-nuit.txt (time 18000).
     */
    @Test
    void enseignes() throws IOException
    {
        final List<String> lines = new ArrayList<>();
        final List<String> night = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        for (final Cadrage cd : CADRAGES)
        {
            Cible t = signTarget(cd.piece());
            final boolean repli = t == null;
            if (repli)
            {
                t = emblemTarget(cd.emblem());
            }
            if (t == null)
            {
                problems.add(cd.batiment() + " : ni enseigne " + cd.piece() + " ni emblème " + cd.emblem() + " dans la cité");
                continue;
            }
            final Pose p = frame(cd, t);
            if (p == null)
            {
                problems.add(cd.batiment() + " : aucun point de vue libre près du cadrage de Duncan " + "(cible " + t + ")");
                continue;
            }
            lines.add(p.line());
            if (cd.nuit())
            {
                night.add(p.named(p.name() + "_nuit").line() + " 18000");
            }
            System.out.println(p.line() + (repli ? "   (enseigne non posée : cadrée sur l'emblème)" : ""));
        }
        final File dir = CiteShots.folder("enseignes");
        Files.writeString(new File(dir, "poses-enseignes.txt").toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        Files.writeString(new File(dir, "poses-enseignes-nuit.txt").toPath(), String.join("\n", night) + "\n", StandardCharsets.UTF_8);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(lines.size() == CADRAGES.size(), "une pose par enseigne : " + lines.size() + " sur " + CADRAGES.size());
    }

    /**
     * The poses of cite-retouches-3 (conception §8), written to build/cite-shots/retouches3/poses-retouches3.txt:
     * <ul>
     *   <li>{@code 93_enseigne_forge_capture4}: Duncan's capture 4 framing (10 blocks, 25° to the left, eye at 4), taken from
     *   where the forge's signboard stood before it was turned, so the new state shows from his point of view;</li>
     *   <li>{@code 93_enseigne_enchanteur_place}: from the middle of the street the Enchanteur's door looks at (the plan's
     *   {@code regarde}), level with the door, toward the giant book;</li>
     *   <li>{@code 94_foule_rue} and {@code 94_foule_rafale}: capture 2, on the diagonale SE at the foot of the mage's tower, the
     *   tower on the left, looking down the street at eye height (RouteShot has no burst mode: the burst pose is the same
     *   framing, captured once more);</li>
     *   <li>{@code 93_interieur_stand_tir}: capture 3, from the counter of the archery range toward the painted backdrop.</li>
     * </ul>
     * The forge's own pose in the axis of the new face is {@code 93_enseigne_forge}, in {@link #enseignes()}.
     */
    @Test
    void retouches3() throws IOException
    {
        final List<String> lines = new ArrayList<>();
        final List<String> problems = new ArrayList<>();

        final Geant.Pose old = CiteEnseignesTest.forgeSignOnTheSpot(SCENE, Direction.SOUTH);
        final List<net.minecraft.core.BlockPos> oldCells = new ArrayList<>();
        for (final net.minecraft.core.BlockPos m : Geant.volume(old.piece()))
        {
            oldCells.add(old.monde(m));
        }
        // Capture 4 has the old signboard and its post 2 or 3 blocks away, on the left, at a player's eye
        final Pose forge = frame(new Cadrage("forge_capture4", "ecriteau_forge", "forgeron", 4, -30, EYE, false), faceOf(oldCells, old.out()));
        add(lines, problems, forge, "forge (cadrage de la capture 4)");

        add(lines, problems, enchanteurPlace(), "enchanteur (centre de la rue devant la porte)");

        final Pose rue = fouleRue();
        add(lines, problems, rue, "foule (cadrage de la capture 2)");
        add(lines, problems, rue == null ? null : rue.named("94_foule_rafale"), "foule en rafale");

        final Cible toile = signTarget("toile_desert");
        // Capture 3 stands at the counter's edge, the pas de tir 2 or 3 blocks ahead: 16.5 blocks from the backdrop (15 is
        // on the pas de tir itself, 18 behind the counter)
        Pose stand = toile == null ? null : frame(new Cadrage("stand_de_tir", "toile_desert", "", 16.5, 0, EYE, false), toile);
        if (stand != null && !enclosed(stand.x(), stand.y(), stand.z()))
        {
            problems.add("93_interieur_stand_tir : caméra hors du stand");
            stand = null;
        }
        add(lines, problems, stand == null ? null : stand.named("93_interieur_stand_tir"), "stand de tir (toile_desert)");

        Files.writeString(new File(CiteShots.folder("retouches3"), "poses-retouches3.txt").toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        lines.forEach(System.out::println);
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    private static void add(final List<String> lines, final List<String> problems, final Pose p, final String what)
    {
        if (p == null)
        {
            problems.add(what + " : aucun point de vue libre");
            return;
        }
        if (!SCENE.roomyEye(p.x(), p.y(), p.z()))
        {
            problems.add(p.name() + " : caméra dans un bloc");
        }
        lines.add(p.line());
    }

    /** The point of a polyline nearest to (x, z), as its distance along the line. */
    private static double along(final double[][] line, final double x, final double z)
    {
        double best = Double.MAX_VALUE;
        double at = 0;
        double run = 0;
        for (int i = 0; i + 1 < line.length; i++)
        {
            final double ax = line[i][0];
            final double az = line[i][1];
            final double dx = line[i + 1][0] - ax;
            final double dz = line[i + 1][1] - az;
            final double len = Math.hypot(dx, dz);
            final double t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / (len * len)));
            final double d = Math.hypot(ax + dx * t - x, az + dz * t - z);
            if (d < best)
            {
                best = d;
                at = run + t * len;
            }
            run += len;
        }
        return at;
    }

    /** The point at distance s along a polyline, and its heading: {x, z, dx, dz}, the heading of length 1. */
    private static double[] pointAt(final double[][] line, final double s)
    {
        double run = 0;
        for (int i = 0; i + 1 < line.length; i++)
        {
            final double dx = line[i + 1][0] - line[i][0];
            final double dz = line[i + 1][1] - line[i][1];
            final double len = Math.hypot(dx, dz);
            if (s <= run + len || i + 2 == line.length)
            {
                final double t = (s - run) / len;
                return new double[] {line[i][0] + dx * t, line[i][1] + dz * t, dx / len, dz / len};
            }
            run += len;
        }
        return null;
    }

    /** The free floor under (x, z) between y0 - 20 and y0 + 2, or MIN_VALUE. */
    private static int floor(final int x, final int z, final int y0)
    {
        for (int y = y0 + 2; y >= y0 - 20; y--)
        {
            if (SCENE.solid(x, y - 1, z) && !SCENE.solid(x, y, z) && !SCENE.solid(x, y + 1, z))
            {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /**
     * From the place in front of the Enchanteur, at a player's eye on the ground (not flying): the spot nearest 18 blocks
     * straight out from the book that sees the book's face whole, with no block at all around the eye and none on the line
     * to the book, leaves and glass included ({@link CiteScene#solid} lets those through, and the first version of this pose
     * stood inside a yew, looking at the sky).
     */
    private static Pose enchanteurPlace()
    {
        final Cible t = signTarget("enseigne_enchanteur");
        if (t == null)
        {
            return null;
        }
        final Direction out = t.out();
        final Direction cw = out.getClockWise();
        Pose best = null;
        double bestScore = -1e9;
        for (double d = 10; d <= 28; d += 1)
        {
            for (double a = -30; a <= 30; a += 5)
            {
                final double r = Math.toRadians(a);
                final double ex = Math.floor(t.x() + (out.getStepX() * Math.cos(r) - cw.getStepX() * Math.sin(r)) * d) + .5;
                final double ez = Math.floor(t.z() + (out.getStepZ() * Math.cos(r) - cw.getStepZ() * Math.sin(r)) * d) + .5;
                final int y = floor((int) Math.floor(ex), (int) Math.floor(ez), (int) t.y() - 8);
                if (y == Integer.MIN_VALUE)
                {
                    continue;
                }
                final double ey = y + EYE;
                final double pitch = pitchTo(ex, ey, ez, t.x(), t.y(), t.z());
                if (pitch < -35 || !bare(ex, ey, ez) || !SCENE.roomyEye(ex, ey, ez) || !clearLine(ex, ey, ez, t.x(), t.y(), t.z()))
                {
                    continue;
                }
                final double score = -Math.abs(d - 18) * 0.5 - Math.abs(a) * 0.12;
                if (score > bestScore)
                {
                    bestScore = score;
                    best = new Pose("93_enseigne_enchanteur_place", ex, ey, ez, yawTo(ex, ez, t.x(), t.z()), pitch, t.x(), t.y(), t.z(), false);
                }
            }
        }
        return best;
    }

    /** Any block drawn at this cell by a building, air excepted: leaves, glass, panes and lanterns count. */
    private static BlockState drawn(final int x, final int y, final int z)
    {
        for (final CiteScene.Part p : SCENE.parts)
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

    /** No block at all in the 3 × 3 × 3 cells around the eye. */
    private static boolean bare(final double ex, final double ey, final double ez)
    {
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dy = -1; dy <= 1; dy++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (drawn((int) Math.floor(ex) + dx, (int) Math.floor(ey) + dy, (int) Math.floor(ez) + dz) != null)
                    {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** No block at all on the segment to the target, its last 1.5 blocks excepted (the book's own cells). */
    private static boolean clearLine(final double ex, final double ey, final double ez, final double tx, final double ty, final double tz)
    {
        final double len = Math.sqrt((tx - ex) * (tx - ex) + (ty - ey) * (ty - ey) + (tz - ez) * (tz - ez));
        final int n = (int) (len * 4);
        for (int i = 1; i < n - 6; i++)
        {
            final double k = (double) i / n;
            if (drawn((int) Math.floor(ex + (tx - ex) * k), (int) Math.floor(ey + (ty - ey) * k), (int) Math.floor(ez + (tz - ez) * k)) != null)
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The see-through square over the left page of the giant book (controle cite-retouches-3, planche z_livre): every block
     * other than air between the 93_enseigne_enchanteur camera and the left half of the book, printed with its owner.
     */
    @Test
    void carreDevantLeLivre()
    {
        final Cible t = signTarget("enseigne_enchanteur");
        assertTrue(t != null, "livre_geant absent");
        final Pose cam = frame(CADRAGES.stream().filter(c -> c.batiment().equals("enchanteur")).findFirst().orElseThrow(), t);
        assertTrue(cam != null, "pas de pose 93_enseigne_enchanteur");
        System.out.println("camera " + cam.line() + " cible " + t);
        final Direction left = t.out().getCounterClockWise();
        final Set<String> seen = new java.util.TreeSet<>();
        for (double u = -7; u <= 7; u += 0.5)
        {
            for (double v = -4; v <= 4; v += 0.5)
            {
                final double tx = t.x() + left.getStepX() * u;
                final double tz = t.z() + left.getStepZ() * u;
                final double ty = t.y() + v;
                final double len = Math.sqrt((tx - cam.x()) * (tx - cam.x()) + (ty - cam.y()) * (ty - cam.y()) + (tz - cam.z()) * (tz - cam.z()));
                final int n = (int) (len * 4);
                for (int i = 1; i < n - 3; i++)
                {
                    final double k = (double) i / n;
                    final int x = (int) Math.floor(cam.x() + (tx - cam.x()) * k);
                    final int y = (int) Math.floor(cam.y() + (ty - cam.y()) * k);
                    final int z = (int) Math.floor(cam.z() + (tz - cam.z()) * k);
                    final BlockState s = drawn(x, y, z);
                    if (s != null)
                    {
                        String owner = "?";
                        for (final CiteScene.Part p : SCENE.parts)
                        {
                            final int[] b = p.bounds();
                            if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5] && p.canvas().drawn(x, y, z) && !p.canvas().get(x, y, z).isAir())
                            {
                                owner = p.job().name();
                            }
                        }
                        seen.add(String.format(Locale.ROOT, "%d %d %d (monde %d %d %d) %s [%s] page %s", x, y, z, OX + x, y + OFF, z, s, owner, u > 0 ? "gauche" : "droite"));
                        break;
                    }
                }
            }
        }
        seen.forEach(System.out::println);
    }

    /**
     * Capture 2: on the diagonale SE, 26 blocks before the point level with the mage's tower door (walking away from the
     * hub, the tower on the left), a block and a half right of the centre line, looking 25 blocks down the street.
     */
    private static Pose fouleRue()
    {
        final fr.kodistan.interregne.cite.CiteCirculation.Door door = PLAN.circulation.doors.get("tour_du_mage");
        final fr.kodistan.interregne.cite.CiteCirculation.Path path = PLAN.circulation.path("diagonale_se");
        if (door == null || path == null)
        {
            return null;
        }
        final double s0 = along(path.line(), door.x(), door.z());
        // Capture 2 has the tower some 25 blocks off on the left, not beside the camera: stand further back toward the hub
        for (int back = 26; back <= 34; back++)
        {
            final double[] p = pointAt(path.line(), s0 - back);
            final double ex = p[0] - p[3] * 1.5;
            final double ez = p[1] + p[2] * 1.5;
            final int y = floor((int) Math.floor(ex), (int) Math.floor(ez), SCENE.terrain.ground((int) Math.floor(ex), (int) Math.floor(ez)) + 1);
            if (y == Integer.MIN_VALUE)
            {
                continue;
            }
            final double ey = y + EYE;
            final double[] q = pointAt(path.line(), s0 + 25);
            final double ty = SCENE.terrain.ground((int) Math.floor(q[0]), (int) Math.floor(q[1])) + 1 + EYE;
            if (SCENE.roomyEye(ex, ey, ez))
            {
                return new Pose("94_foule_rue", ex, ey, ez, yawTo(ex, ez, q[0], q[1]), pitchTo(ex, ey, ez, q[0], ty, q[1]), q[0], ty, q[1], false);
            }
        }
        return null;
    }

    private static Pose frame(final Cadrage cd, final Cible t)
    {
        final Direction out = t.out();
        final Direction cw = out.getClockWise();
        Pose best = null;
        double bestScore = -1e9;
        for (double d = Math.max(4, cd.distance() - 6); d <= cd.distance() + 6; d += 1)
        {
            for (double a = cd.angle() - 30; a <= cd.angle() + 30; a += 5)
            {
                // cw is the viewer's left when facing the façade, so a positive angle (right) goes against it
                final double r = Math.toRadians(a);
                final double ex = t.x() + (out.getStepX() * Math.cos(r) - cw.getStepX() * Math.sin(r)) * d;
                final double ez = t.z() + (out.getStepZ() * Math.cos(r) - cw.getStepZ() * Math.sin(r)) * d;
                final int bx = (int) Math.floor(ex);
                final int bz = (int) Math.floor(ez);
                int floor = Integer.MIN_VALUE;
                for (int y = (int) t.y() + 2; y >= (int) t.y() - 20; y--)
                {
                    if (SCENE.solid(bx, y - 1, bz) && !SCENE.solid(bx, y, bz) && !SCENE.solid(bx, y + 1, bz))
                    {
                        floor = y;
                        break;
                    }
                }
                if (floor == Integer.MIN_VALUE)
                {
                    continue;
                }
                for (double h = EYE; h <= Math.max(EYE, cd.oeil()) + 4; h += 0.5)
                {
                    final double ey = floor + h;
                    if (!SCENE.roomyEye(ex, ey, ez) || !SCENE.sees(ex, ey, ez, t.x(), t.y(), t.z(), 0.5))
                    {
                        continue;
                    }
                    final double pitch = pitchTo(ex, ey, ez, t.x(), t.y(), t.z());
                    if (pitch < -50 || pitch > 50)
                    {
                        continue;
                    }
                    final double score = -Math.abs(d - cd.distance()) * 0.5 - Math.abs(a - cd.angle()) * 0.12 - Math.abs(h - cd.oeil()) * 0.6;
                    if (score > bestScore)
                    {
                        bestScore = score;
                        best = new Pose("93_enseigne_" + cd.batiment(), ex, ey, ez, yawTo(ex, ez, t.x(), t.z()), pitch, t.x(), t.y(), t.z(), false);
                    }
                }
            }
        }
        return best;
    }
}
