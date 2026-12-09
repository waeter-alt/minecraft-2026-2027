package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CiteCirculation.Door;
import fr.kodistan.interregne.cite.CiteCirculation.Lot;
import fr.kodistan.interregne.cite.CiteCirculation.Path;
import fr.kodistan.interregne.cite.CiteCirculation.Zone;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Doors of the logical plan in the generated city (conception B1 §4, §2.5; B2b §8, §9), on {@link CiteScene}:
 * <ul>
 *   <li>{@code doorsReachPath}: every declared door of a building or a lot is a door block (lower half) where the plan puts
 *   it: within one block of its "porte_batiment" when the plan declares the building's own door apart from the plot's
 *   entrance, else in the edge row of its plot on its declared side, within one block of the declared point along that
 *   side; from the cell in front of it a walker ({@link SceneWalker}: one block up or down per step, two free blocks, real
 *   collisions) reaches the path or square it looks at in 40 steps at most, through the plot's entrance. An open entrance
 *   ("entree_ouverte") has a threshold a body stands in instead of a door. A stall has a counter (the market's stall
 *   block) instead of a door.</li>
 *   <li>{@code movedPlotsMeetTheirStreet}: a moved plot's height differs by one block at most from the town ground in front
 *   of its door, unless the walk from that door to its street succeeds anyway (a ramp the generator laid).</li>
 *   <li>{@code noDoubleEntry} (B2b §8.3): no door, gate, open trapdoor nor lone frame on the way from the plot's entrance
 *   to the building's door, and no door anywhere with the open sky on both sides.</li>
 *   <li>{@code doorsOpenInward} (B2b §9.2): every door's closed leaf is on its outer side (the side reached from the
 *   street without going through a door), so it opens inward; the two leaves of a double door have their hinges on the
 *   pair's outer edges. The report sorts the faults by place: a plot's entrance (portals and old edge doors, which the
 *   structure tasks remove or move), a declared building door, or elsewhere.</li>
 *   <li>{@code reproductionDesPortesVuesParDuncan} (B2b §9.3 step 1): a measure, never a failure, of the doors of
 *   Duncan's captures 02 to 04 and of the shops of the square.</li>
 * </ul>
 * The B2b rules ({@code noDoubleEntry}, {@code doorsOpenInward}, the building door at "porte_batiment" with no fallback
 * to the edge) only run with CITE_B2B_STRICT=1 while the structures are being rebuilt (conception B2b §8.2); without it
 * {@code doorsReachPath} still accepts a door left on the plot's edge when none stands at "porte_batiment" yet.
 */
class CiteDoorsTest
{
    private static final int MAX_STEPS = 40;
    private static final int MAX_CELLS = 400_000;
    /** The B2b rules are enforced (conception B2b §8.2): set by the integration task, or by a structure task for its own faults. */
    static final boolean STRICT = "1".equals(System.getenv("CITE_B2B_STRICT"));
    /**
     * Plots left out of {@code noDoubleEntry}, each with its reason. The palace's gate is the entrance of the court of
     * honour, not a block in front of a building's door, and the palace is a reserved element (conception B2b §8.1;
     * question to Duncan, §17 point 3).
     */
    private static final Map<String, String> NO_DOUBLE_ENTRY_EXEMPT = Map.of("palais_imperial",
      "portail de la cour d'honneur : zone réservée, gardé en attendant la décision de Duncan (conception B2b §8.1)");
    /** How far a side of a door is walked, doors closed, to find the street. */
    private static final int SIDE_STEPS = 80;
    private static final int SIDE_CELLS = 30_000;

    private final CiteScene  scene  = CiteScene.get();
    private final CitePlan   plan   = scene.plan;
    private final SceneWalker walker = new SceneWalker(scene);

    /**
     * A declared door to check: who, its point (the plot's entrance), its side (null for a stall), its plot, the
     * building's own door when the plan puts it apart ("porte_batiment", else null), and whether that is an open threshold.
     */
    private record Declared(String id, Door door, Direction side, Element plot, double[] building, boolean open)
    {
    }

    @Test
    void doorsReachPath()
    {
        final CiteCirculation c = plan.circulation;
        assertNotNull(c, "no logical plan");
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (final Declared d : declared())
        {
            checked++;
            final String failure = d.side() == null ? stall(d) : door(d);
            if (failure != null)
            {
                failures.add(failure);
            }
        }
        assertTrue(checked >= 25, "only " + checked + " declared doors");
        assertTrue(failures.isEmpty(), failures.size() + " door(s) out of " + checked + ":\n  " + String.join("\n  ", failures));
    }

    @Test
    void movedPlotsMeetTheirStreet()
    {
        final CiteCirculation c = plan.circulation;
        assertNotNull(c, "no logical plan");
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (final Declared d : declared())
        {
            final String owner = d.id().contains(".") ? d.id().substring(0, d.id().indexOf('.')) : d.id();
            if (d.side() == null || !c.moved.contains(owner))
            {
                continue;
            }
            checked++;
            final int[] front = front(d);
            final int ground = scene.terrain.ground(front[0], front[1]);
            final int y = plan.element(owner).y();
            if (Math.abs(y - ground) <= 1)
            {
                continue;
            }
            final int[] found = buildingDoor(d);
            final SceneWalker.Walk walk = found == null ? null : walkOut(d, found);
            if (walk == null || !walk.found())
            {
                failures.add(d.id() + " : y " + y + ", sol devant la porte " + ground + " en " + front[0] + " " + front[1] + ", sans rampe franchissable");
            }
        }
        assertTrue(checked >= 14, "only " + checked + " doors of moved plots");
        assertTrue(failures.isEmpty(), failures.size() + " moved plot(s) off their street:\n  " + String.join("\n  ", failures));
    }

    /**
     * No double entry (conception B2b §8.3): on the shortest walk from the street in front of the plot's entrance to the
     * building's door (or open threshold), no other door, gate or open trapdoor beside the way at a walker's height, and
     * no lone frame (a lintel over two jambs with the open sky just before and just after it); and nowhere in the city a
     * door with the open sky on both sides.
     */
    @Test
    void noDoubleEntry()
    {
        Assumptions.assumeTrue(STRICT, "CITE_B2B_STRICT=1 : règle B2b, sautée tant que les structures sont refaites");
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (final Declared d : declared())
        {
            final String owner = d.id().contains(".") ? d.id().substring(0, d.id().indexOf('.')) : d.id();
            if (d.side() == null || "parcelle".equals(d.plot().kind()) || NO_DOUBLE_ENTRY_EXEMPT.containsKey(owner))
            {
                continue;
            }
            checked++;
            final int[] target = d.open() ? threshold(d) : buildingDoor(d);
            final int[] front = front(d);
            final SceneWalker.Cell start = walker.stand(front[0], front[1], d.plot().y() + 1, 6);
            if (target == null || start == null)
            {
                failures.add(d.id() + " : " + (target == null ? "porte du bâtiment introuvable" : "rien où poser le pied devant l'entrée " + front[0] + " " + front[1]));
                continue;
            }
            final SceneWalker.Walk walk = walker.walk(start, (x, y, z) -> x == target[0] && z == target[2] && Math.abs(y - target[1]) <= 1, MAX_STEPS, MAX_CELLS);
            if (!walk.found())
            {
                failures.add(d.id() + " : porte du bâtiment en " + target[0] + " " + target[1] + " " + target[2] + " hors d'atteinte depuis l'entrée");
                continue;
            }
            final List<SceneWalker.Cell> path = walk.path();
            for (int i = 0; i < path.size(); i++)
            {
                final SceneWalker.Cell c = path.get(i);
                final SceneWalker.Cell prev = path.get(Math.max(0, i - 1));
                final SceneWalker.Cell next = path.get(Math.min(path.size() - 1, i + 1));
                final int tx = Integer.signum(next.x() - prev.x());
                final int tz = Integer.signum(next.z() - prev.z());
                for (int k = -1; k <= 1; k++)
                {
                    for (int dy = 0; dy <= 1; dy++)
                    {
                        final int x = c.x() + k * tz;
                        final int z = c.z() + k * tx;
                        final BlockState s = scene.drawnState(x, c.y() + dy, z);
                        if (s == null || sameDoor(target, s, x, c.y() + dy, z))
                        {
                            continue;
                        }
                        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock
                              || (s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN)))
                        {
                            failures.add(d.id() + " : " + CiteChecks.blockId(s) + " en " + x + " " + (c.y() + dy) + " " + z + " sur le chemin de l'entrée à la porte");
                        }
                    }
                }
                if (i > 0 && i < path.size() - 1 && (tx == 0) != (tz == 0) && loneFrame(c, tx, tz))
                {
                    failures.add(d.id() + " : cadre isolé (linteau sur deux montants, ciel ouvert avant et après) en " + c.x() + " " + c.y() + " " + c.z());
                }
            }
        }
        for (final int[] door : allDoors().keySet().stream().map(CiteDoorsTest::unkey).toList())
        {
            if (inExempt(door))
            {
                continue;
            }
            final Direction n = CiteChecks.closedSide(scene.drawnState(door[0], door[1], door[2]));
            if (openSky(door[0] + n.getStepX(), door[1], door[2] + n.getStepZ()) && openSky(door[0] - n.getStepX(), door[1], door[2] - n.getStepZ()))
            {
                failures.add("porte devant rien (ciel ouvert des deux côtés) en " + door[0] + " " + door[1] + " " + door[2] + " (" + allDoors().get(key(door)) + ")");
            }
        }
        System.out.println("noDoubleEntry : " + checked + " entrées contrôlées ; exemptées : " + NO_DOUBLE_ENTRY_EXEMPT + "\n  " + String.join("\n  ", failures));
        assertTrue(checked >= 20, "only " + checked + " entrances");
        assertTrue(failures.isEmpty(), failures.size() + " double entrée(s) :\n  " + String.join("\n  ", failures));
    }

    /** Whether this door block is the building's door itself or the other leaf of its pair. */
    private static boolean sameDoor(final int[] door, final BlockState s, final int x, final int y, final int z)
    {
        return s.getBlock() instanceof DoorBlock && Math.abs(y - door[1]) <= 1 && Math.abs(x - door[0]) + Math.abs(z - door[2]) <= 1;
    }

    /** A lintel two blocks over the feet, jambs on both sides, the open sky just before and just after. */
    private boolean loneFrame(final SceneWalker.Cell c, final int tx, final int tz)
    {
        if (scene.collision(c.x(), c.y() + 2, c.z()) <= 0)
        {
            return false;
        }
        for (final int k : new int[] {-1, 1})
        {
            for (int dy = 0; dy <= 1; dy++)
            {
                if (scene.collision(c.x() + k * tz, c.y() + dy, c.z() + k * tx) <= 0)
                {
                    return false;
                }
            }
        }
        return openSky(c.x() - tx, c.y(), c.z() - tz) && openSky(c.x() + tx, c.y(), c.z() + tz);
    }

    /** Nothing over a feet cell from two to ten blocks up. */
    private boolean openSky(final int x, final int y, final int z)
    {
        for (int dy = 2; dy <= 10; dy++)
        {
            if (scene.collision(x, y + dy, z) > 0)
            {
                return false;
            }
        }
        return true;
    }

    private boolean inExempt(final int[] door)
    {
        for (final String id : NO_DOUBLE_ENTRY_EXEMPT.keySet())
        {
            final Element e = plan.element(id);
            if (e != null && e.shape().containsBlock(door[0], door[2]))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Doors open inward (conception B2b §9.2). The outer side of a door is the one a walker reaches from the street (a
     * path, a square, a bridge, a forecourt, a road, or a plot's declared entrance) without going through a door; the
     * closed leaf must lie on it (read on the game's shape, {@link CiteChecks#closedSide}). A declared building door must
     * have one side out and one in. Doors with no side out are inner doors: only their hinges are checked. Two leaves side
     * by side in one wall, paired from one end of the row, have their hinges on the pair's outer edges. Writes the count
     * by structure to build/cite-portes-sens.txt.
     */
    @Test
    void doorsOpenInward() throws IOException
    {
        Assumptions.assumeTrue(STRICT, "CITE_B2B_STRICT=1 : règle B2b, sautée tant que les structures sont refaites");
        final SceneWalker closed = new SceneWalker(scene, true);
        final Map<Long, String> doors = allDoors();
        final Map<String, int[]> byOwner = new TreeMap<>();
        final List<String> sense = new ArrayList<>();
        final List<String> hinges = new ArrayList<>();
        final List<String> both = new ArrayList<>();
        int inner = 0;
        final Map<Long, Integer> side = new HashMap<>();
        for (final Map.Entry<Long, String> e : doors.entrySet())
        {
            final int[] d = unkey(e.getKey());
            final BlockState s = scene.drawnState(d[0], d[1], d[2]);
            final Direction n = CiteChecks.closedSide(s);
            final boolean leafSideOut = reachesStreet(closed, d[0] + n.getStepX(), d[1], d[2] + n.getStepZ());
            final boolean otherSideOut = reachesStreet(closed, d[0] - n.getStepX(), d[1], d[2] - n.getStepZ());
            final int[] count = byOwner.computeIfAbsent(e.getValue(), k -> new int[4]);
            count[0]++;
            side.put(e.getKey(), leafSideOut == otherSideOut ? 0 : leafSideOut ? 1 : -1);
            if (leafSideOut && otherSideOut)
            {
                both.add(e.getValue() + " " + d[0] + " " + d[1] + " " + d[2]);
                count[3]++;
            }
            else if (!leafSideOut && !otherSideOut)
            {
                inner++;
            }
            else if (otherSideOut)
            {
                sense.add(e.getValue() + " : porte en " + d[0] + " " + d[1] + " " + d[2] + ", battant fermé côté " + n + ", qui est l'intérieur [" + placeOf(d[0], d[2]) + "]");
                count[1]++;
            }
        }
        for (final Map.Entry<Long, String> e : doors.entrySet())
        {
            final int[] d = unkey(e.getKey());
            final BlockState s = scene.drawnState(d[0], d[1], d[2]);
            final Direction n = CiteChecks.closedSide(s);
            final Direction plus = n.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            if (leaf(d[0] - plus.getStepX(), d[1], d[2] - plus.getStepZ(), n))
            {
                continue;
            }
            // The start of a row of leaves in one wall: pair them from this end
            final List<int[]> row = new ArrayList<>();
            int[] at = d;
            while (leaf(at[0], at[1], at[2], n))
            {
                row.add(at);
                at = new int[] {at[0] + plus.getStepX(), at[1], at[2] + plus.getStepZ()};
            }
            for (int i = 0; i + 1 < row.size(); i += 2)
            {
                final int[] a = row.get(i);
                final int[] b = row.get(i + 1);
                final Direction ha = CiteChecks.hingeSide(scene.drawnState(a[0], a[1], a[2]));
                final Direction hb = CiteChecks.hingeSide(scene.drawnState(b[0], b[1], b[2]));
                if (ha != plus.getOpposite() || hb != plus)
                {
                    hinges.add(e.getValue() + " : double porte en " + a[0] + " " + a[1] + " " + a[2] + " et " + b[0] + " " + b[1] + " " + b[2] + ", charnières " + ha
                                 + " / " + hb + " au lieu de " + plus.getOpposite() + " / " + plus + " [" + placeOf(a[0], a[2]) + "]");
                    byOwner.get(e.getValue())[2]++;
                }
            }
        }
        final List<String> neither = new ArrayList<>();
        for (final Declared d : declared())
        {
            if (d.side() == null || d.open() || "parcelle".equals(d.plot().kind()))
            {
                continue;
            }
            final int[] found = buildingDoor(d);
            if (found != null && side.getOrDefault(key(found), 0) == 0)
            {
                neither.add(d.id() + " : porte du bâtiment en " + found[0] + " " + found[1] + " " + found[2] + " sans dedans ni dehors (" + (both.stream()
                  .anyMatch(b -> b.endsWith(" " + found[0] + " " + found[1] + " " + found[2])) ? "deux côtés dehors" : "aucun côté joignable depuis la rue") + ")");
            }
        }
        final StringBuilder report = new StringBuilder("Sens des portes (CiteDoorsTest.doorsOpenInward) : ").append(doors.size()).append(" portes, ")
          .append(sense.size()).append(" à l'envers, ").append(hinges.size()).append(" doubles portes aux charnières fautives, ").append(both.size())
          .append(" ouvertes des deux côtés, ").append(inner).append(" intérieures\n");
        // Where the faults stand: a fault on a plot's edge is a portal (or an old door) the structure tasks remove or move,
        // which is not a door of a building looking the wrong way (B2b §9.3 step 3)
        for (final String place : PLACES)
        {
            final long s = sense.stream().filter(l -> l.endsWith("[" + place + "]")).count();
            final long h = hinges.stream().filter(l -> l.endsWith("[" + place + "]")).count();
            report.append("  ").append(place).append(" : ").append(s).append(" à l'envers, ").append(h).append(" paires aux charnières fautives\n");
        }
        report.append("Par structure (portes / à l'envers / paires fautives / deux côtés dehors) :\n");
        byOwner.forEach((owner, n) -> report.append("  ").append(owner).append(" : ").append(n[0]).append(" / ").append(n[1]).append(" / ").append(n[2]).append(" / ")
          .append(n[3]).append('\n'));
        report.append("À l'envers :\n");
        sense.forEach(l -> report.append("  ").append(l).append('\n'));
        report.append("Charnières :\n");
        hinges.forEach(l -> report.append("  ").append(l).append('\n'));
        report.append("Deux côtés dehors :\n");
        both.forEach(l -> report.append("  ").append(l).append('\n'));
        report.append("Portes de bâtiment sans dedans ni dehors :\n");
        neither.forEach(l -> report.append("  ").append(l).append('\n'));
        System.out.println(report);
        Files.writeString(new File(buildFolder(), "cite-portes-sens.txt").toPath(), report.toString(), StandardCharsets.UTF_8);
        final List<String> failures = new ArrayList<>(sense);
        failures.addAll(hinges);
        failures.addAll(neither);
        assertTrue(failures.isEmpty(), failures.size() + " faute(s) de sens ou de charnière (détail : build/cite-portes-sens.txt) :\n  " + String.join("\n  ", failures));
    }

    /** Whether a lower door half whose closed leaf lies on side {@code n} stands here. */
    private boolean leaf(final int x, final int y, final int z, final Direction n)
    {
        final BlockState s = scene.drawnState(x, y, z);
        return s != null && s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && CiteChecks.closedSide(s) == n;
    }

    private static final String PLACE_ENTREE_A_PART = "entrée de parcelle, porte du bâtiment déclarée ailleurs (portail ou ancienne porte au bord)";
    private static final String PLACE_ENTREE = "entrée de parcelle, seule porte déclarée";
    private static final String PLACE_BATIMENT = "porte du bâtiment (porte_batiment)";
    private static final String PLACE_AILLEURS = "ailleurs (remparts, palais, portes de côté, intérieur)";
    private static final List<String> PLACES = List.of(PLACE_ENTREE_A_PART, PLACE_ENTREE, PLACE_BATIMENT, PLACE_AILLEURS);

    /**
     * Where a door stands in the plan: within two blocks of a declared building door, else of a plot's entrance (where the
     * portals stand: when the plan puts the building's door apart, a door there is a portal or an old door to be moved),
     * else elsewhere.
     */
    private String placeOf(final int x, final int z)
    {
        for (final Declared d : declared())
        {
            if (d.side() != null && d.building() != null && near(x, z, buildingCell(d), 2))
            {
                return PLACE_BATIMENT;
            }
        }
        for (final Declared d : declared())
        {
            if (d.side() != null && near(x, z, edgeCell(d), 2))
            {
                return d.building() != null || d.open() ? PLACE_ENTREE_A_PART : PLACE_ENTREE;
            }
        }
        return PLACE_AILLEURS;
    }

    private static boolean near(final int x, final int z, final int[] cell, final int r)
    {
        return Math.max(Math.abs(x - cell[0]), Math.abs(z - cell[1])) <= r;
    }

    /**
     * Reproduction of the doors Duncan saw (B2b §9.3 step 1, his captures 02 to 04 of 2026-12-08, and the shops of the
     * square): for each of those plots, every door at its entrance and at its building door, read in the generated city
     * as the game would draw it. Which side of the cell the closed leaf is on (street or inside: a door opens away from
     * it), and for a pair, where the hinges are as seen from the street. A measure, not a rule: it never fails, it writes
     * build/cite-portes-reproduction.txt for the task's report.
     */
    @Test
    void reproductionDesPortesVuesParDuncan() throws IOException
    {
        final Map<String, String> spots = new LinkedHashMap<>();
        spots.put("stand_de_tir_a_l_arc", "capture 02 (stand de tir, portail d'un battant)");
        spots.put("ecuries", "capture 03 (écuries, portail à deux battants)");
        spots.put("casino", "capture 04 (portail à deux battants, dés du casino)");
        spots.put("hotel_des_ventes", "boutique de la place (HdV)");
        spots.put("banque_imperiale", "boutique de la place (banque)");
        spots.put("taverne_auberge", "boutique de la place (taverne)");
        final StringBuilder report = new StringBuilder("Reproduction des portes vues par Duncan (CiteDoorsTest.reproductionDesPortesVuesParDuncan)\n")
          .append("Une porte s'ouvre à l'opposé du côté où est son battant fermé : battant côté rue = s'ouvre vers l'intérieur (juste).\n");
        int found = 0;
        for (final Declared d : declared())
        {
            final String what = spots.get(d.id());
            if (what == null || d.side() == null)
            {
                continue;
            }
            report.append(what).append(" : ").append(d.id()).append(", rue côté ").append(d.side()).append(", entrée ").append(d.door().x()).append(' ')
              .append(d.door().z()).append(d.building() != null ? ", porte du bâtiment " + d.building()[0] + " " + d.building()[1] : "")
              .append(d.open() ? ", entrée ouverte" : "").append('\n');
            final List<int[]> doors = new ArrayList<>(doorsAround(d, edgeCell(d)));
            if (d.building() != null)
            {
                doorsAround(d, buildingCell(d)).stream().filter(p -> doors.stream().noneMatch(q -> java.util.Arrays.equals(p, q))).forEach(doors::add);
            }
            if (doors.isEmpty())
            {
                report.append("  aucune porte à l'entrée ni à la porte du bâtiment\n");
            }
            for (final int[] p : doors)
            {
                found++;
                final BlockState s = scene.drawnState(p[0], p[1], p[2]);
                final Direction leaf = CiteChecks.closedSide(s);
                final String sense = leaf == d.side() ? "battant fermé côté rue, s'ouvre vers l'intérieur"
                  : leaf == d.side().getOpposite() ? "battant fermé côté intérieur, s'ouvre vers la rue (À L'ENVERS)" : "porte de côté (mur perpendiculaire à la rue)";
                report.append("  ").append(CiteChecks.blockId(s)).append(" en ").append(p[0]).append(' ').append(p[1]).append(' ').append(p[2]).append(" [")
                  .append(placeOf(p[0], p[2])).append("] : facing ").append(s.getValue(DoorBlock.FACING)).append(", hinge ").append(s.getValue(DoorBlock.HINGE))
                  .append(", ").append(sense);
                final Direction along = leaf.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
                final BlockState next = scene.drawnState(p[0] + along.getStepX(), p[1], p[2] + along.getStepZ());
                if (next != null && next.getBlock() instanceof DoorBlock && next.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && CiteChecks.closedSide(next) == leaf)
                {
                    final Direction ha = CiteChecks.hingeSide(s);
                    final Direction hb = CiteChecks.hingeSide(next);
                    report.append(" ; paire avec ").append(p[0] + along.getStepX()).append(' ').append(p[1]).append(' ').append(p[2] + along.getStepZ()).append(" : ")
                      .append(ha == along && hb == along.getOpposite() ? "charnières au milieu, poignées aux bords (À L'ENVERS d'une double porte vanilla)"
                        : ha == along.getOpposite() && hb == along ? "charnières aux bords, poignées au milieu (juste)" : "charnières du même côté " + ha + " / " + hb);
                }
                report.append('\n');
            }
        }
        report.append(found).append(" portes lues\n");
        System.out.println(report);
        Files.writeString(new File(buildFolder(), "cite-portes-reproduction.txt").toPath(), report.toString(), StandardCharsets.UTF_8);
    }

    /** Lower door halves within two blocks (both ways) of a cell, around the plot's height, in a stable order. */
    private List<int[]> doorsAround(final Declared d, final int[] cell)
    {
        final List<int[]> doors = new ArrayList<>();
        for (int x = cell[0] - 2; x <= cell[0] + 2; x++)
        {
            for (int z = cell[1] - 2; z <= cell[1] + 2; z++)
            {
                final int g = scene.terrain.ground(x, z);
                for (int y = Math.min(g, d.plot().y()) - 6; y <= Math.max(g, d.plot().y()) + 12; y++)
                {
                    final BlockState s = scene.drawnState(x, y, z);
                    if (s != null && s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                    {
                        doors.add(new int[] {x, y, z});
                    }
                }
            }
        }
        return doors;
    }

    private Set<Long> streetEntrances;

    /** From the cell beside a door, doors closed: does a walker reach the street? */
    private boolean reachesStreet(final SceneWalker closed, final int x, final int y, final int z)
    {
        final SceneWalker.Cell start = closed.stand(x, z, y, 1);
        if (start == null)
        {
            return false;
        }
        return closed.walk(start, (wx, wy, wz) -> street(wx, wz), SIDE_STEPS, SIDE_CELLS).found();
    }

    /** A column of a path, square, bridge, forecourt or road, or within one block of a plot's declared entrance. */
    private boolean street(final int x, final int z)
    {
        final CiteCirculation c = plan.circulation;
        for (final Path p : c.paths)
        {
            if (p.paved() && p.containsBlock(x, z))
            {
                return true;
            }
        }
        for (final List<Zone> zones : List.of(c.squares, c.cleared, c.bridges))
        {
            for (final Zone zone : zones)
            {
                if (zone.drawn() && zone.containsBlock(x, z))
                {
                    return true;
                }
            }
        }
        for (final CitePlan.Line road : plan.roads)
        {
            if (CitePlan.Geo.distToPolyline(road.points(), false, x + 0.5, z + 0.5) <= road.width() / 2)
            {
                return true;
            }
        }
        if (streetEntrances == null)
        {
            streetEntrances = new java.util.HashSet<>();
            for (final Declared d : declared())
            {
                if (d.side() == null)
                {
                    continue;
                }
                final int[] f = front(d);
                streetEntrances.add(columnKey(f[0], f[1]));
            }
        }
        return streetEntrances.contains(columnKey(x, z));
    }

    private static long columnKey(final int x, final int z)
    {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private Map<Long, String> doorsCache;

    /** Every lower door half drawn in the city → the job that drew it. */
    private Map<Long, String> allDoors()
    {
        if (doorsCache == null)
        {
            doorsCache = new TreeMap<>();
            for (final CiteScene.Part part : scene.parts)
            {
                part.canvas().forEach((x, y, z, s) -> {
                    if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && scene.drawnState(x, y, z) == s)
                    {
                        doorsCache.putIfAbsent(key(new int[] {x, y, z}), part.job().name());
                    }
                });
            }
        }
        return doorsCache;
    }

    private static long key(final int[] p)
    {
        return net.minecraft.core.BlockPos.asLong(p[0], p[1], p[2]);
    }

    private static int[] unkey(final long k)
    {
        return new int[] {net.minecraft.core.BlockPos.getX(k), net.minecraft.core.BlockPos.getY(k), net.minecraft.core.BlockPos.getZ(k)};
    }

    /** build/, found above the test classes. */
    static File buildFolder()
    {
        File build = new File(java.net.URLDecoder.decode(CiteDoorsTest.class.getProtectionDomain().getCodeSource().getLocation().getPath(), StandardCharsets.UTF_8));
        while (build != null && !build.getName().equals("build"))
        {
            build = build.getParentFile();
        }
        assertNotNull(build, "no build folder above the test classes");
        return build;
    }

    /** Every building door and every lot door of the logical plan, in plan order. */
    private List<Declared> declared()
    {
        final CiteCirculation c = plan.circulation;
        final List<Declared> list = new ArrayList<>();
        for (final Map.Entry<String, Door> e : c.doors.entrySet())
        {
            final Element plot = plan.element(e.getKey());
            final Direction side = e.getValue().facade() == null ? null : CiteCirculation.cardinal(e.getValue().facade());
            if (plot == null || side == null)
            {
                continue;
            }
            list.add(new Declared(e.getKey(), e.getValue(), side, plot, c.buildingDoors.get(e.getKey()), c.openEntries.contains(e.getKey())));
        }
        for (final Map.Entry<String, List<Lot>> e : c.lots.entrySet())
        {
            final Element parent = plan.element(e.getKey());
            for (final Lot lot : e.getValue())
            {
                if (lot.door() == null || parent == null)
                {
                    continue;
                }
                final Direction side = lot.facade() == null ? null : CiteCirculation.cardinal(lot.facade());
                final Element plot = new Element(e.getKey() + "." + lot.id(), parent.ref(), lot.id(), parent.kind(), parent.y(), lot.shape(), parent.structure(), null,
                  lot.data());
                list.add(new Declared(plot.id(), lot.door(), side, plot, c.buildingDoors.get(plot.id()), c.openEntries.contains(plot.id())));
            }
        }
        return list;
    }

    /** Null when the door is there and leads to its street, else what is wrong. */
    private String door(final Declared d)
    {
        if ("parcelle".equals(d.plot().kind()))
        {
            return bareEdge(d);
        }
        if (d.open() && STRICT)
        {
            final int[] threshold = threshold(d);
            final int[] cell = d.building() != null ? buildingCell(d) : edgeCell(d);
            return threshold == null ? d.id() + " : entrée ouverte sans seuil libre de 2 blocs en " + cell[0] + " " + cell[1] : walkFrom(d, threshold, "seuil ouvert");
        }
        final int[] found = buildingDoor(d);
        if (found == null)
        {
            final int[] threshold = d.open() ? threshold(d) : null;
            if (threshold != null)
            {
                return walkFrom(d, threshold, "seuil ouvert");
            }
            final int[] cell = d.building() != null ? buildingCell(d) : edgeCell(d);
            return d.id() + " : " + (d.open() ? "ni seuil ouvert ni porte" : "pas de porte") + (d.building() != null ? " à ±1 de la porte du bâtiment "
              : " dans la rangée du bord " + d.door().facade() + " à ±1 de ") + cell[0] + " " + cell[1];
        }
        return walkFrom(d, found, "porte");
    }

    /** The walk from the cell in front of a door (or from a threshold) to what the plot looks at, through its entrance. */
    private String walkFrom(final Declared d, final int[] found, final String what)
    {
        final SceneWalker.Walk walk = what.equals("porte") ? walkOut(d, found) : walkFromThreshold(d, found);
        if (walk == null)
        {
            return d.id() + " : " + what + " en " + found[0] + " " + found[1] + " " + found[2] + ", rien où poser le pied devant "
              + column(found[0] + d.side().getStepX(), found[1], found[2] + d.side().getStepZ());
        }
        if (!walk.found())
        {
            return d.id() + " : " + what + " en " + found[0] + " " + found[1] + " " + found[2] + ", « " + d.door().looksAt() + " » hors d'atteinte en "
              + MAX_STEPS + " pas";
        }
        if (STRICT && d.building() != null && !throughEntrance(d, walk))
        {
            return d.id() + " : " + what + " en " + found[0] + " " + found[1] + " " + found[2] + ", le chemin vers « " + d.door().looksAt()
              + " » ne passe pas par l'entrée de la parcelle " + d.door().x() + " " + d.door().z();
        }
        return null;
    }

    /** Whether a walk goes by the plot's entrance: within one block of its edge cell or of the cell in front of it. */
    private static boolean throughEntrance(final Declared d, final SceneWalker.Walk walk)
    {
        final int[] edge = edgeCell(d);
        final int[] front = front(d);
        for (final SceneWalker.Cell c : walk.path())
        {
            if (Math.max(Math.abs(c.x() - edge[0]), Math.abs(c.z() - edge[1])) <= 1 || Math.max(Math.abs(c.x() - front[0]), Math.abs(c.z() - front[1])) <= 1)
            {
                return true;
            }
        }
        return false;
    }

    /**
     * The building's door: at its "porte_batiment" when the plan declares one (strictly there in strict mode; else, while
     * the structures still keep their door on the edge, the edge row as before), on the edge row otherwise.
     */
    private int[] buildingDoor(final Declared d)
    {
        if (d.building() == null)
        {
            return findDoor(d);
        }
        final int[] own = findDoorNear(d, buildingCell(d));
        return own != null || STRICT ? own : findDoor(d);
    }

    /** The plot cell just behind the declared building door's outer face. */
    private static int[] buildingCell(final Declared d)
    {
        final Direction in = d.side().getOpposite();
        return new int[] {(int) Math.floor(d.building()[0] + 0.5 * in.getStepX()), (int) Math.floor(d.building()[1] + 0.5 * in.getStepZ())};
    }

    /** The lower half of a door within one block (both ways) of a cell, the nearest one; null when there is none. */
    private int[] findDoorNear(final Declared d, final int[] cell)
    {
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                final int x = cell[0] + dx;
                final int z = cell[1] + dz;
                final int g = scene.terrain.ground(x, z);
                for (int y = Math.min(g, d.plot().y()) - 6; y <= Math.max(g, d.plot().y()) + 12; y++)
                {
                    final BlockState s = scene.drawnState(x, y, z);
                    if (s == null || !(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER)
                    {
                        continue;
                    }
                    // The lowest door of the column: a balcony door above the house door is not the way in
                    final double dist = Math.abs(dx) + Math.abs(dz) + (y - d.plot().y() + 6) * 0.001;
                    if (dist < bestDistance)
                    {
                        bestDistance = dist;
                        best = new int[] {x, y, z};
                    }
                }
            }
        }
        return best;
    }

    /** An open entrance's threshold {x, y, z}: where a body stands at the declared building door (or edge), two blocks free. */
    private int[] threshold(final Declared d)
    {
        final int[] cell = d.building() != null ? buildingCell(d) : edgeCell(d);
        final SceneWalker.Cell c = walker.stand(cell[0], cell[1], d.plot().y() + 1, 3);
        return c == null ? null : new int[] {c.x(), c.y(), c.z()};
    }

    private SceneWalker.Walk walkFromThreshold(final Declared d, final int[] t)
    {
        final String target = d.door().looksAt();
        return walker.walk(new SceneWalker.Cell(t[0], t[1], t[2]), (x, y, z) -> looksAt(target, x, z), MAX_STEPS, MAX_CELLS);
    }

    /**
     * A bare plot (kind "parcelle": a hut plot the generator leaves empty) has no door block: the edge cell at its declared
     * point must be standable and lead to what it looks at.
     */
    private String bareEdge(final Declared d)
    {
        final int[] cell = edgeCell(d);
        final SceneWalker.Cell start = walker.stand(cell[0], cell[1], d.plot().y() + 1, 6);
        if (start == null)
        {
            return d.id() + " : parcelle nue, rien où poser le pied au bord en " + cell[0] + " " + cell[1];
        }
        final SceneWalker.Walk walk = walker.walk(start, (x, y, z) -> looksAt(d.door().looksAt(), x, z), MAX_STEPS, MAX_CELLS);
        return walk.found() ? null : d.id() + " : parcelle nue, bord en " + cell[0] + " " + cell[1] + ", « " + d.door().looksAt() + " » hors d'atteinte";
    }

    /**
     * A stall: its counter within two blocks of the declared point, and the square it looks at within reach. The counter
     * blocks near the declared point (the middle of the front) are tried nearest first, and the first one with room to stand
     * in front is walked from: on a turned stall, an end of the counter row sits behind a corner post, which says nothing
     * about whether the stall can be served.
     */
    private String stall(final Declared d)
    {
        final double px = d.door().x();
        final double pz = d.door().z();
        final List<int[]> counters = new ArrayList<>();
        for (int x = (int) Math.floor(px) - 2; x <= (int) Math.floor(px) + 2; x++)
        {
            for (int z = (int) Math.floor(pz) - 2; z <= (int) Math.floor(pz) + 2; z++)
            {
                if (Math.hypot(x + 0.5 - px, z + 0.5 - pz) > 2.0)
                {
                    continue;
                }
                final int g = scene.terrain.ground(x, z);
                for (int y = g - 3; y <= g + 4; y++)
                {
                    final BlockState s = scene.drawnState(x, y, z);
                    if (s != null && isCounter(s))
                    {
                        counters.add(new int[] {x, y, z});
                        break;
                    }
                }
            }
        }
        if (counters.isEmpty())
        {
            return d.id() + " : pas de comptoir à 2 blocs de " + px + " " + pz;
        }
        counters.sort(java.util.Comparator.comparingDouble(k -> Math.hypot(k[0] + 0.5 - px, k[2] + 0.5 - pz)));
        // In front of the counter, away from the stall's centre
        final double[] centre = d.plot().shape().v();
        final double dx = px - centre[0];
        final double dz = pz - centre[1];
        final Direction out = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        for (final int[] k : counters)
        {
            final SceneWalker.Cell start = walker.stand(k[0] + out.getStepX(), k[2] + out.getStepZ(), k[1], 2);
            if (start != null)
            {
                final SceneWalker.Walk walk = walker.walk(start, (wx, wy, wz) -> looksAt(d.door().looksAt(), wx, wz), MAX_STEPS, MAX_CELLS);
                return walk.found() ? null : d.id() + " : comptoir en " + k[0] + " " + k[1] + " " + k[2] + ", « " + d.door().looksAt() + " » hors d'atteinte";
            }
        }
        final int[] k = counters.get(0);
        return d.id() + " : comptoir en " + k[0] + " " + k[1] + " " + k[2] + " (et " + (counters.size() - 1) + " autres), rien où poser le pied devant";
    }

    private static boolean isCounter(final BlockState s)
    {
        final String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return path.equals("etal_marche") || path.equals("barrel");
    }

    /** The plot cell just inside the declared point: the cell a door on that side would fill. */
    private static int[] edgeCell(final Declared d)
    {
        final double px = d.door().x();
        final double pz = d.door().z();
        final int x = switch (d.side())
        {
            case EAST -> (int) Math.ceil(px) - 1;
            case WEST -> (int) Math.floor(px);
            default -> (int) Math.floor(px);
        };
        final int z = switch (d.side())
        {
            case SOUTH -> (int) Math.ceil(pz) - 1;
            case NORTH -> (int) Math.floor(pz);
            default -> (int) Math.floor(pz);
        };
        return new int[] {x, z};
    }

    /** The town cell in front of the declared door. */
    private static int[] front(final Declared d)
    {
        final int[] cell = edgeCell(d);
        return new int[] {cell[0] + d.side().getStepX(), cell[1] + d.side().getStepZ()};
    }

    /**
     * The lower half of a door in the edge row (exactly) within one block along the side, {x, y, z}; the nearest one to the
     * declared point. Null when there is none.
     */
    private int[] findDoor(final Declared d)
    {
        final int[] cell = edgeCell(d);
        final boolean alongX = d.side().getAxis() == Direction.Axis.Z;
        int[] best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int k = -1; k <= 1; k++)
        {
            final int x = alongX ? cell[0] + k : cell[0];
            final int z = alongX ? cell[1] : cell[1] + k;
            final int g = scene.terrain.ground(x, z);
            for (int y = Math.min(g, d.plot().y()) - 6; y <= Math.max(g, d.plot().y()) + 12; y++)
            {
                final BlockState s = scene.drawnState(x, y, z);
                if (s == null || !(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER)
                {
                    continue;
                }
                final double dist = Math.abs(k) + Math.abs(y - d.plot().y() - 1) * 0.01;
                if (dist < bestDistance)
                {
                    bestDistance = dist;
                    best = new int[] {x, y, z};
                }
            }
        }
        return best;
    }

    /** What stands in a column around a door's sill, for a failure message: y=block (collision). */
    private String column(final int x, final int y, final int z)
    {
        final StringBuilder b = new StringBuilder("(sol " + scene.terrain.ground(x, z) + " ;");
        for (int dy = -3; dy <= 3; dy++)
        {
            final BlockState s = scene.drawnState(x, y + dy, z);
            b.append(' ').append(y + dy).append('=').append(s == null ? "-" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath()).append('/')
              .append(scene.collision(x, y + dy, z));
        }
        return b.append(')').toString();
    }

    /** The walk from the cell in front of a found door to what it looks at; null when nobody can stand there. */
    private SceneWalker.Walk walkOut(final Declared d, final int[] door)
    {
        final SceneWalker.Cell start = walker.stand(door[0] + d.side().getStepX(), door[2] + d.side().getStepZ(), door[1], 1);
        if (start == null)
        {
            return null;
        }
        final String target = d.door().looksAt();
        return walker.walk(start, (x, y, z) -> looksAt(target, x, z), MAX_STEPS, MAX_CELLS);
    }

    private final Map<String, Element> refs = new LinkedHashMap<>();

    /** Whether a column belongs to the path, square, forecourt or element a door looks at. */
    private boolean looksAt(final String target, final int x, final int z)
    {
        if (target == null)
        {
            return false;
        }
        final CiteCirculation c = plan.circulation;
        final Path path = c.path(target);
        if (path != null)
        {
            return path.containsBlock(x, z);
        }
        for (final List<Zone> zones : List.of(c.squares, c.cleared, c.bridges))
        {
            for (final Zone zone : zones)
            {
                if (!zone.id().equals(target))
                {
                    continue;
                }
                if (zone.drawn())
                {
                    return zone.containsBlock(x, z);
                }
                final Element e = zone.ref() == null ? null : refs.computeIfAbsent(zone.ref(), plan::element);
                return e != null && e.shape().containsBlock(x, z);
            }
        }
        final Element e = refs.computeIfAbsent(target, plan::element);
        return e != null && e.shape().containsBlock(x, z);
    }
}
