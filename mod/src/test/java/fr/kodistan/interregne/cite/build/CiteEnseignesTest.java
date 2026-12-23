package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteCirculation;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.kit.GeantBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name signs of the shops (cite-retouches-2, conception §2.4 and §9): each giant sign piece is found in its building's
 * canvas, by its tiles once exported from Blockbench or by its stand-in concrete until then, and must
 * <ul>
 *   <li>face the building's declared façade and stand in the zone the table below gives (height above the building's
 *   ground, footprint of the plot);</li>
 *   <li>have its back to the wall: every cell has a solid block, or another cell of the piece, right behind it, and a post
 *   (the signboards) stands on solid ground;</li>
 *   <li>a signboard on posts, which has no wall to read its back from, is read from before its face (its painted board: the
 *   rows the piece fills across its whole width, not the feet of the posts under it): the two cells in front of each cell of
 *   the face are free (air, or a low floor one steps over), and the face looks at no wall of its own building within three
 *   blocks (cite-retouches-3: turned on the spot, the forge's would have pressed its face against the front wall);</li>
 *   <li>cover nothing: no window behind a cell, and none of the eight cells around an emblem ({@link Devanture}), in the
 *   emblem's plane, belongs to the sign. An emblem may hang in front of a sign cell: depth is not part of that rule.</li>
 * </ul>
 * Only the cells {@link Geant#volume} gives count (the hollows under a signboard are free). A sign that no job has placed yet
 * is reported as skipped, not failed, since the building tasks land after the data; {@code ./gradlew test -Dinterregne.enseignes.strict=true} (build.gradle forwards it to the test JVM)
 * turns that into a failure, and the integration pass sets it.
 */
class CiteEnseignesTest
{
    private static final boolean STRICT = Boolean.getBoolean("interregne.enseignes.strict");

    /**
     * One expected sign. {@code dyMin}..{@code dyMax}: the rows of the piece, in blocks above the building's ground
     * ({@code Element.y()}), conception §3; a block of tolerance is added either side. {@code post}: a signboard on posts.
     * {@code reserved}: placing it is a decision left to Duncan, so its absence is skipped even in strict mode; once placed,
     * it is checked like the others. {@code face}: the way the painted face looks, in the building's own frame (south is the
     * façade the plan declares): only a piece turned that way is found.
     */
    record Sign(String piece, String element, String building, int dyMin, int dyMax, boolean post, boolean reserved, Direction face)
    {
        Sign(final String piece, final String element, final String building, final int dyMin, final int dyMax, final boolean post)
        {
            this(piece, element, building, dyMin, dyMax, post, false, Direction.SOUTH);
        }

        Sign(final String piece, final String element, final String building, final int dyMin, final int dyMax, final boolean post, final boolean reserved)
        {
            this(piece, element, building, dyMin, dyMax, post, reserved, Direction.SOUTH);
        }
    }

    /** Sign → building → expected zone, one row per building of the retouches (conception §2.3 and §3). */
    static final List<Sign> SIGNS = List.of(
      new Sign("enseigne_bazar", "bazar", "Bazar", 6, 8, false),
      new Sign("enseigne_apothicaire", "apothicaire", "Apothicaire", 8, 9, false),
      // Faces the alley along the east flank (Forge, cite-retouches-3): turned on the spot its face would touch the front wall
      new Sign("ecriteau_forge", "forge", "Forge", 0, 2, true, false, Direction.EAST),
      new Sign("enseigne_stand_tir", "stand_de_tir_a_l_arc", "Stand de tir", 7, 9, false),
      // The drum of the tower is flat only from x 8 to 12 at z 18 (ribs at x 7 and 13 sit at z 17): a sign of 7 would have
      // air behind its ends, so whether and how to hang it is Duncan's call (TourDuMage)
      new Sign("enseigne_mage", "tour_du_mage", "Tour du mage", 8, 10, false, true),
      new Sign("enseigne_armurerie", "atelier_d_armes", "Armurerie", 6, 7, false),
      new Sign("enseigne_hotel_ventes", "hotel_des_ventes", "Hôtel des ventes", 8, 9, false),
      new Sign("ecriteau_ecuries", "ecuries", "Écuries", 0, 2, true),
      new Sign("enseigne_bijouterie", "bijouterie", "Bijouterie", 9, 9, false),
      new Sign("enseigne_pub", "taverne_auberge", "Auberge", 10, 12, false));

    private final CiteScene scene = CiteScene.get();

    @Test
    void tableNamesRealPiecesAndBuildings()
    {
        final Set<String> pieces = new HashSet<>();
        final Set<String> buildings = new HashSet<>();
        for (final Sign s : SIGNS)
        {
            assertTrue(pieces.add(s.piece()), "piece listed twice: " + s.piece());
            assertTrue(buildings.add(s.element()), "building listed twice: " + s.element());
            assertNotNull(Geant.piece(s.piece()), s.piece());
            assertNotNull(scene.plan.element(s.element()), "no element " + s.element() + " in the plan");
            assertNotNull(facade(s), s.element() + ": no cardinal façade declared in the plan");
            assertTrue(!s.post() || !Geant.piece(s.piece()).creux().isEmpty(), s.piece() + ": a signboard on posts has a hollow under its board");
        }
        System.out.println("CiteEnseignesTest : " + SIGNS.size() + " enseignes attendues");
    }

    @TestFactory
    Stream<DynamicTest> oneCasePerBuilding()
    {
        return SIGNS.stream().map(s -> DynamicTest.dynamicTest(s.building() + " : " + s.piece(), () -> check(s)));
    }

    private void check(final Sign sign)
    {
        final CiteScene.Part part = part(sign.element());
        assertNotNull(part, "no building " + sign.element() + " in the scene");
        final Geant.Piece piece = Geant.piece(sign.piece());
        final Direction out = Frame.facing(facade(sign)).rotate(sign.face());
        final Element e = part.job().element();
        final List<Set<BlockPos>> found = find(part.canvas(), piece, out);
        if (found.isEmpty())
        {
            Assumptions.assumeFalse(sign.reserved(), sign.piece() + " : pose réservée à Duncan, pas encore tranchée");
            Assumptions.assumeTrue(STRICT, sign.piece() + " pas encore posée dans " + sign.element());
            throw new AssertionError(sign.piece() + " n'est posée nulle part dans " + sign.element() + ", tournée vers " + out);
        }
        final List<String> reasons = new ArrayList<>();
        for (final Set<BlockPos> cells : found)
        {
            final String why = problem(sign, part, e, piece, out, cells);
            if (why == null)
            {
                return;
            }
            reasons.add(why);
        }
        throw new AssertionError(sign.piece() + " dans " + sign.element() + " : " + String.join(" | ", reasons));
    }

    /** Null when the placed cells keep every rule, else the first one broken. */
    private String problem(final Sign sign, final CiteScene.Part part, final Element e, final Geant.Piece piece, final Direction out, final Set<BlockPos> cells)
    {
        final double[] b = e.shape().bounds();
        final int lo = e.y() + sign.dyMin() - 1;
        final int hi = e.y() + sign.dyMax() + 1;
        for (final BlockPos w : cells)
        {
            if (w.getX() < Math.floor(b[0]) - 2 || w.getX() > Math.ceil(b[2]) + 2 || w.getZ() < Math.floor(b[1]) - 2 || w.getZ() > Math.ceil(b[3]) + 2)
            {
                return "cellule " + w.toShortString() + " hors de la parcelle";
            }
            if (w.getY() < lo || w.getY() > hi)
            {
                return "cellule " + w.toShortString() + " hors de la bande de hauteur " + lo + "…" + hi;
            }
        }
        final Direction back = out.getOpposite();
        final int foot = lowest(cells);
        for (final BlockPos w : cells)
        {
            if (sign.post())
            {
                if (w.getY() == foot && !scene.solid(w.getX(), w.getY() - 1, w.getZ()))
                {
                    return "pied " + w.toShortString() + " sans sol plein dessous";
                }
                continue;
            }
            final BlockPos behind = w.relative(back);
            if (cells.contains(behind))
            {
                continue;
            }
            if (!backed(behind))
            {
                return "cellule " + w.toShortString() + " sans mur plein derrière";
            }
            if (glassy(behind))
            {
                return "cellule " + w.toShortString() + " devant une fenêtre " + behind.toShortString();
            }
        }
        if (sign.post())
        {
            final String front = clearBefore(scene, part, cells, out);
            if (front != null)
            {
                return front;
            }
        }
        return aroundEmblems(part, cells);
    }

    /**
     * Null when a signboard can be read from before its face: the two cells in front of each cell of the face hold nothing
     * one would bump into (a slab or a carpet is fine), and no wall of its own building stands within three blocks in front.
     * The face is the board, the rows holding as many cells as the widest one: the posts' feet under it may stand behind a
     * paddock rail (the stables') without hiding a letter.
     */
    static String clearBefore(final CiteScene scene, final CiteScene.Part part, final Set<BlockPos> cells, final Direction out)
    {
        final Map<Integer, Integer> perRow = new LinkedHashMap<>();
        for (final BlockPos w : cells)
        {
            perRow.merge(w.getY(), 1, Integer::sum);
        }
        final int widest = perRow.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (final BlockPos w : cells)
        {
            if (cells.contains(w.relative(out)) || perRow.get(w.getY()) < widest)
            {
                continue;
            }
            for (int k = 1; k <= 3; k++)
            {
                final BlockPos p = w.relative(out, k);
                final BlockState own = part.canvas().drawn(p.getX(), p.getY(), p.getZ()) ? part.canvas().get(p.getX(), p.getY(), p.getZ()) : null;
                if (own != null && !own.isAir() && own.canOcclude())
                {
                    return "face de " + w.toShortString() + " contre un mur du bâtiment à " + k + " bloc(s), en " + p.toShortString();
                }
                if (k <= 2 && (scene.solid(p.getX(), p.getY(), p.getZ()) || scene.collision(p.getX(), p.getY(), p.getZ()) > 0.5))
                {
                    return "case " + p.toShortString() + " pas libre devant la face de " + w.toShortString();
                }
            }
        }
        return null;
    }

    /**
     * The forge's signboard where cite-retouches-2 set it (Forge: anchor x 18, z 21 of the building's frame, one block over
     * the ground at x 9, z 20), turned toward {@code face} in that frame: what the forge would hold if it had simply been
     * turned on the spot. The cells and the way it looks, in plan coordinates.
     */
    static Geant.Pose forgeSignOnTheSpot(final CiteScene scene, final Direction face)
    {
        final CiteScene.Part part = forgePart(scene);
        final Site site = part.job().site(scene.plan, scene.terrain, new MemoryCanvas());
        final Frame f = site.frame();
        final BlockPos anchor = new BlockPos(f.x(18, 21), site.ground(9, 20) + 1, f.z(18, 21));
        return Geant.pose(Geant.piece("ecriteau_forge"), anchor, f.toParent(face));
    }

    private static CiteScene.Part forgePart(final CiteScene scene)
    {
        for (final CiteScene.Part p : scene.parts)
        {
            final Element e = p.job().element();
            if (e != null && e.id().equals("forge"))
            {
                return p;
            }
        }
        throw new AssertionError("pas de forge dans la scène");
    }

    /**
     * The rule « read from before its face » refuses the forge's signboard turned 180° on the spot (Duncan's request read
     * literally), and the two ways the conception weighs (§4) are measured and printed for the report.
     */
    @Test
    void forgeSignTurnedOnTheSpotIsRefused()
    {
        final CiteScene.Part part = forgePart(scene);
        final Geant.Pose onTheSpot = forgeSignOnTheSpot(scene, Direction.NORTH);
        final String why = clearBefore(scene, part, solid(onTheSpot), onTheSpot.out());
        System.out.println("CiteEnseignesTest : écriteau de la forge tourné de 180° sur place : " + why);
        assertNotNull(why, "tourné de 180° sur place, l'écriteau de la forge passerait la règle « devant libre »");
        final Site site = part.job().site(scene.plan, scene.terrain, new MemoryCanvas());
        final Frame f = site.frame();
        final int y = site.ground(9, 20) + 1;
        for (int z0 = 12; z0 <= 18; z0++)
        {
            final Geant.Pose p = Geant.pose(Geant.piece("ecriteau_forge"), new BlockPos(f.x(18, z0), y, f.z(18, z0)), f.toParent(Direction.EAST));
            System.out.println("  candidat 1 (90°, flanc est, z " + z0 + "…" + (z0 + 3) + ") : " + verdict(clearBefore(scene, part, solid(p), p.out())));
        }
        for (int z = 23; z <= 24; z++)
        {
            final Geant.Pose p = Geant.pose(Geant.piece("ecriteau_forge"), new BlockPos(f.x(14, z), y, f.z(14, z)), f.toParent(Direction.NORTH));
            System.out.println("  candidat 2 (180°, avancé en z " + z + ", x 14…17) : " + verdict(clearBefore(scene, part, solid(p), p.out())));
        }
    }

    private static String verdict(final String why)
    {
        return why == null ? "passe" : why;
    }

    /** Whether a block of the scene stands here that is not air. */
    private boolean backed(final BlockPos p)
    {
        final BlockState s = scene.drawnState(p.getX(), p.getY(), p.getZ());
        return scene.solid(p.getX(), p.getY(), p.getZ()) || (s != null && !s.isAir());
    }

    private boolean glassy(final BlockPos p)
    {
        final BlockState s = scene.drawnState(p.getX(), p.getY(), p.getZ());
        return s != null && s.getBlock().getDescriptionId().contains("glass");
    }

    private static int lowest(final Set<BlockPos> cells)
    {
        int y = Integer.MAX_VALUE;
        for (final BlockPos w : cells)
        {
            y = Math.min(y, w.getY());
        }
        return y;
    }

    /** None of the eight cells around an emblem, in its plane (across and up), belongs to the sign. */
    private String aroundEmblems(final CiteScene.Part part, final Set<BlockPos> cells)
    {
        final List<String> clash = new ArrayList<>();
        part.canvas().forEach((x, y, z, s) -> {
            if (!clash.isEmpty() || !Devanture.isSign(s))
            {
                return;
            }
            final Direction side = Devanture.facingOf(s).getClockWise();
            for (int a = -1; a <= 1; a++)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    final BlockPos n = new BlockPos(x + side.getStepX() * a, y + dy, z + side.getStepZ() * a);
                    if ((a != 0 || dy != 0) && cells.contains(n))
                    {
                        clash.add("cellule " + n.toShortString() + " contre l'emblème en " + x + " " + y + " " + z);
                        return;
                    }
                }
            }
        });
        return clash.isEmpty() ? null : clash.get(0);
    }

    /**
     * Every placement of the piece in this canvas whose front looks toward {@code out}: the tiles when exported (one pose per
     * origin), else the stand-in concrete over exactly the cells of {@link Geant#volume}. The cells returned are the solid
     * ones only, the hollows excluded.
     */
    private static List<Set<BlockPos>> find(final MemoryCanvas canvas, final Geant.Piece piece, final Direction out)
    {
        final Map<BlockPos, Set<BlockPos>> poses = new LinkedHashMap<>();
        final BlockState stand = Geant.repli(piece);
        final List<BlockPos> standCells = new ArrayList<>();
        canvas.forEach((x, y, z, s) -> {
            if (s.getBlock() instanceof GeantBlock g && g.piece().equals(piece.id()) && s.getValue(GeantBlock.FACING) == out)
            {
                final Geant.Pose pose = Geant.poseOf(piece, new BlockPos(x, y, z), s.getValue(GeantBlock.PART), out);
                poses.computeIfAbsent(pose.origine(), o -> solid(pose));
            }
            else if (s == stand)
            {
                standCells.add(new BlockPos(x, y, z));
            }
        });
        if (poses.isEmpty() && !Geant.exportee(piece.id()))
        {
            for (final BlockPos origin : standCells)
            {
                final Set<BlockPos> cells = new LinkedHashSet<>();
                for (final BlockPos m : Geant.volume(piece))
                {
                    final BlockPos w = origin.offset(Geant.offset(piece, m, out));
                    if (canvas.get(w.getX(), w.getY(), w.getZ()) != stand)
                    {
                        cells.clear();
                        break;
                    }
                    cells.add(w);
                }
                if (!cells.isEmpty())
                {
                    poses.putIfAbsent(origin, cells);
                }
            }
        }
        return new ArrayList<>(poses.values());
    }

    private static Set<BlockPos> solid(final Geant.Pose pose)
    {
        final Set<BlockPos> cells = new LinkedHashSet<>();
        for (final BlockPos m : Geant.volume(pose.piece()))
        {
            cells.add(pose.monde(m));
        }
        return cells;
    }

    private CiteScene.Part part(final String element)
    {
        for (final CiteScene.Part p : scene.parts)
        {
            final Element e = p.job().element();
            if (e != null && e.id().equals(element))
            {
                return p;
            }
        }
        return null;
    }

    private Direction facade(final Sign sign)
    {
        final String f = scene.plan.circulation.facades.get(sign.element());
        return f == null ? null : CiteCirculation.cardinal(f);
    }

    @Test
    void everyTableRowIsOneDynamicCase()
    {
        assertEquals(10, SIGNS.size(), "nine buildings get a sign (conception §2.3), plus the jeweller's (cite-retouches-3, §5)");
    }
}
