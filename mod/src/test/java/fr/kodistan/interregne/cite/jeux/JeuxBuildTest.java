package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteChecks;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.CiteShots;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.kit.GeantBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The closed archery range on its real plot (cite-retouches-1, T6): the shooting volume left empty, the desert backdrop
 * at the end of the lane, a building one leaves only by its door, the giant target and the trade's sign on the door's
 * front, both vendors, sound roofs, nothing floating. Pictures in build/cite-shots/jeux/.
 * Run: ./gradlew test --tests '*JeuxBuildTest'
 */
class JeuxBuildTest
{
    private static final CitePlan    PLAN    = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final String      ELEMENT = "stand_de_tir_a_l_arc";

    private static Job          job;
    private static MemoryCanvas canvas;
    private static Marker       anchor;

    @BeforeAll
    static void build()
    {
        job = CiteRegistry.get().allJobs(PLAN).stream().filter(j -> j.name().equals(StandDeTir.ID + "/" + ELEMENT)).findFirst().orElseThrow();
        canvas = job.build(PLAN, TERRAIN);
        final List<Marker> anchors = canvas.markers().stream()
          .filter(m -> m.kind() == Marker.Kind.COMPTOIR && m.id().equals("interregne:" + ArcheryRange.BLOCK)).toList();
        assertEquals(1, anchors.size(), "one pas de tir");
        anchor = anchors.get(0);
        CiteShots.all(canvas, CiteShots.folder("jeux"), ELEMENT);
    }

    @Test
    void thePasDeTirLooksDownTheLaneAndTheShootingVolumeIsEmpty()
    {
        // The plot faces the passage on its north edge; the lane runs across the plot, toward the plan's west
        assertEquals(Direction.NORTH, Site.entrance(PLAN, job.element()), "door on the passage");
        final Direction along = anchor.facing();
        assertTrue(along.getAxis().isHorizontal());
        final Direction across = along.getClockWise();
        final List<String> problems = new ArrayList<>();
        for (int a = 1; a <= StandDeTir.LANE_FREE_END - StandDeTir.ANCHOR_X; a++)
        {
            for (int w = -StandDeTir.LANE_HALF; w <= StandDeTir.LANE_HALF; w++)
            {
                for (int h = 0; h < StandDeTir.SHOT_HEIGHT; h++)
                {
                    final int x = anchor.x() + along.getStepX() * a + across.getStepX() * w;
                    final int z = anchor.z() + along.getStepZ() * a + across.getStepZ() * w;
                    final BlockState s = canvas.get(x, anchor.y() + h, z);
                    if (!s.isAir() && problems.size() < 8)
                    {
                        problems.add(s.getBlock().getName().getString() + " in the shooting volume at " + x + " " + (anchor.y() + h) + " " + z);
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(StandDeTir.MAX_DEPTH >= 15, "room for the farthest target row of the design (15 blocks)");
    }

    @Test
    void theDesertBackdropClosesTheLane()
    {
        final Direction along = anchor.facing();
        final Direction across = along.getClockWise();
        final int a = StandDeTir.LANE_FREE_END - StandDeTir.ANCHOR_X + 1;
        int toile = 0;
        for (int w = -StandDeTir.LANE_HALF; w <= StandDeTir.LANE_HALF; w++)
        {
            for (int h = 0; h < 8; h++)
            {
                final BlockState s = canvas.get(anchor.x() + along.getStepX() * a + across.getStepX() * w, anchor.y() + h, anchor.z() + along.getStepZ() * a + across.getStepZ() * w);
                assertTrue(!s.isAir(), "backdrop cell " + w + "/" + h + " is empty");
                if (s.getBlock() instanceof GeantBlock g && g.piece().equals("toile_desert"))
                {
                    toile++;
                }
            }
        }
        assertTrue(toile > 0, "the backdrop is the toile_desert piece");
    }

    /**
     * From the pas de tir, walking or flying through every cell a body can pass (a closed door stops it), one never gets
     * out of the walls; the door is reached.
     */
    @Test
    void oneLeavesOnlyByTheDoor()
    {
        final Site site = job.site(PLAN, TERRAIN, new MemoryCanvas());
        final int ax = Math.min(site.planX(StandDeTir.X0, StandDeTir.ZB), site.planX(StandDeTir.X1, StandDeTir.ZF));
        final int bx = Math.max(site.planX(StandDeTir.X0, StandDeTir.ZB), site.planX(StandDeTir.X1, StandDeTir.ZF));
        final int az = Math.min(site.planZ(StandDeTir.X0, StandDeTir.ZB), site.planZ(StandDeTir.X1, StandDeTir.ZF));
        final int bz = Math.max(site.planZ(StandDeTir.X0, StandDeTir.ZB), site.planZ(StandDeTir.X1, StandDeTir.ZF));
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        final Set<BlockPos> seen = new HashSet<>();
        final BlockPos start = new BlockPos(anchor.x(), anchor.y(), anchor.z());
        queue.add(start);
        seen.add(start);
        boolean door = false;
        while (!queue.isEmpty())
        {
            final BlockPos p = queue.poll();
            assertTrue(p.getX() > ax && p.getX() < bx && p.getZ() > az && p.getZ() < bz, "out of the walls at " + p.toShortString());
            for (final Direction d : Direction.values())
            {
                final BlockPos n = p.relative(d);
                final BlockState s = canvas.get(n.getX(), n.getY(), n.getZ());
                door |= s.getBlock() instanceof DoorBlock;
                if (Math.abs(n.getY() - anchor.y()) > 30 || !s.getCollisionShape(EmptyBlockGetter.INSTANCE, n).isEmpty() || !seen.add(n))
                {
                    continue;
                }
                queue.add(n);
            }
        }
        assertTrue(door, "the door is reached from the pas de tir");
    }

    @Test
    void theGiantTargetAndTheSignAreOnTheDoorsFront()
    {
        final double[] b = job.element().shape().bounds();
        final int front = (int) Math.ceil(b[1] - 0.5);
        final List<String> problems = new ArrayList<>();
        final int[] giant = {0};
        final int[] signs = {0};
        canvas.forEach((x, y, z, s) -> {
            if (s.getBlock() instanceof GeantBlock g && g.piece().equals("enseigne_cible_geante"))
            {
                giant[0]++;
                if (z != front)
                {
                    problems.add("giant target off the front at " + x + " " + y + " " + z);
                }
            }
            if (Devanture.isSign(s))
            {
                signs[0]++;
                if (z != front || Devanture.facingOf(s) != Direction.NORTH)
                {
                    problems.add("sign off the front at " + x + " " + y + " " + z);
                }
            }
        });
        assertTrue(giant[0] > 0, "the giant target sign");
        assertEquals(1, signs[0], "the trade's sign");
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    @Test
    void bothVendorsAreThere()
    {
        for (final String vendor : List.of("maitre_du_tir", ArcheryService.VENDOR))
        {
            assertEquals(1, canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.PNJ && m.id().equals(vendor)).count(), vendor);
        }
        assertEquals(1, canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.ANIMAL && m.id().equals("minecraft:text_display")).count(),
          "the board of the best shooters");
    }

    @Test
    void roofsWallsAndDoorHold()
    {
        final List<String> problems = new ArrayList<>();
        problems.addAll(CiteChecks.roofsClimb(canvas));
        problems.addAll(CiteChecks.roofsClosed(canvas));
        problems.addAll(CiteChecks.nothingFloats(canvas, TERRAIN::ground));
        problems.addAll(CiteChecks.insidePlot(canvas, job.element().shape()::containsBlock));
        problems.addAll(CiteChecks.entrance(canvas, job.structure().structure(), Site.entrance(PLAN, job.element()), job.element().shape()::containsBlock,
          TERRAIN::ground));
        assertTrue(problems.isEmpty(), "\n  " + String.join("\n  ", problems));
    }
}
