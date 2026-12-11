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
     * it is checked like the others.
     */
    record Sign(String piece, String element, String building, int dyMin, int dyMax, boolean post, boolean reserved)
    {
        Sign(final String piece, final String element, final String building, final int dyMin, final int dyMax, final boolean post)
        {
            this(piece, element, building, dyMin, dyMax, post, false);
        }
    }

    /** Sign → building → expected zone, one row per building of the retouches (conception §2.3 and §3). */
    static final List<Sign> SIGNS = List.of(
      new Sign("enseigne_bazar", "bazar", "Bazar", 6, 8, false),
      new Sign("enseigne_apothicaire", "apothicaire", "Apothicaire", 8, 9, false),
      new Sign("ecriteau_forge", "forge", "Forge", 0, 2, true),
      new Sign("enseigne_stand_tir", "stand_de_tir_a_l_arc", "Stand de tir", 7, 9, false),
      // The drum of the tower is flat only from x 8 to 12 at z 18 (ribs at x 7 and 13 sit at z 17): a sign of 7 would have
      // air behind its ends, so whether and how to hang it is Duncan's call (TourDuMage)
      new Sign("enseigne_mage", "tour_du_mage", "Tour du mage", 8, 10, false, true),
      new Sign("enseigne_armurerie", "atelier_d_armes", "Armurerie", 6, 7, false),
      new Sign("enseigne_hotel_ventes", "hotel_des_ventes", "Hôtel des ventes", 8, 9, false),
      new Sign("ecriteau_ecuries", "ecuries", "Écuries", 0, 2, true),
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
        final Direction out = facade(sign);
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
        return aroundEmblems(part, cells);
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
        assertEquals(9, SIGNS.size(), "nine buildings get a sign (conception §2.3)");
    }
}
