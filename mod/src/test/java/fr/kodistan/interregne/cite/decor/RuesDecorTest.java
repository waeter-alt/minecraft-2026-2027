package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.CiteRegistry.Job;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the "rues" and "decor" work sites promise: water stays in its channels and bowls, the lanes added for the corners
 * do not turn any building toward another street, the ten or more decorative corners are all there and alive.
 */
class RuesDecorTest
{
    private static final CitePlan PLAN = CitePlan.load();
    private static final CiteTerrain TERRAIN = new CiteTerrain(PLAN);
    private static final CiteRegistry REGISTRY = CiteRegistry.get();

    /**
     * A water block must have no air beside it or under it at the same level: it would flow out when the world ticks.
     */
    @Test
    void waterStaysWhereItIsPut()
    {
        final List<String> problems = new ArrayList<>();
        final List<Job> jobs = new ArrayList<>();
        jobs.addAll(REGISTRY.jobs(PLAN, CiteRegistry.RUES));
        jobs.addAll(REGISTRY.jobs(PLAN, CiteRegistry.DECOR));
        for (final Job job : jobs)
        {
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            canvas.forEach((x, y, z, s) -> {
                if (!s.is(Blocks.WATER) || problems.size() > 8 || CitePlan.Geo.distToPolyline(PLAN.hexagon, true, x + 0.5, z + 0.5) < 8)
                {
                    return;
                }
                for (final Direction d : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN})
                {
                    final int nx = x + d.getStepX();
                    final int ny = y + d.getStepY();
                    final int nz = z + d.getStepZ();
                    final boolean open = canvas.drawn(nx, ny, nz) ? canvas.isAir(nx, ny, nz) : ny > TERRAIN.ground(nx, nz);
                    if (open)
                    {
                        problems.add(job.name() + ": water at " + x + " " + y + " " + z + " is open toward " + d);
                        return;
                    }
                }
            });
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
    }

    /**
     * The sentiers to the corners must not change where any building's door faces.
     */
    @Test
    void sentiersDoNotTurnBuildings()
    {
        final CitePlan without = CitePlan.load();
        // The plan logique renamed them sentier_puits, sentier_kiosque… (they replace the old « Sentier du … »)
        without.roads.removeIf(r -> r.name().toLowerCase(Locale.ROOT).startsWith("sentier"));
        assertTrue(without.roads.size() < PLAN.roads.size(), "the sentiers are in the plan");
        final List<String> turned = new ArrayList<>();
        for (final Element e : PLAN.elements)
        {
            if (e.kind().equals("batiment") || e.kind().equals("maisons") || e.kind().equals("parcelle"))
            {
                if (Site.entrance(without, without.element(e.id())) != Site.entrance(PLAN, e))
                {
                    turned.add(e.id());
                }
            }
        }
        assertTrue(turned.isEmpty(), "turned toward another street: " + turned);
    }

    @Test
    void atLeastEightCornersAndTheyLive()
    {
        final List<Job> corners = new ArrayList<>();
        for (final Job job : REGISTRY.jobs(PLAN, CiteRegistry.DECOR))
        {
            if (job.element() != null && job.element().data().has("coin"))
            {
                corners.add(job);
            }
        }
        assertTrue(corners.size() >= 10, "corners: " + corners.size());
        final Set<String> kinds = new HashSet<>();
        final Set<String> animals = new HashSet<>();
        for (final Job job : corners)
        {
            kinds.add(job.structure().id());
            final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
            canvas.markers().stream().filter(m -> m.kind() == Marker.Kind.ANIMAL).forEach(m -> animals.add(m.id()));
            assertTrue(canvas.size() > 150, job.name() + " is too bare: " + canvas.size() + " blocks");
        }
        assertTrue(kinds.size() >= 9, "different corners: " + kinds);
        assertTrue(animals.containsAll(Set.of("minecraft:cat", "minecraft:chicken", "minecraft:frog", "minecraft:parrot")), "animals: " + animals);
    }

    /**
     * Where a street climbs by a block, a stair makes the way walkable; the rues layer holds a good many.
     */
    @Test
    void streetsHaveRampsWhereTheyClimb()
    {
        final Job job = REGISTRY.jobs(PLAN, CiteRegistry.RUES).get(0);
        final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
        final int[] stairs = {0};
        canvas.forEach((x, y, z, s) -> {
            if (s.is(Blocks.STONE_BRICK_STAIRS) || s.is(Blocks.COBBLESTONE_STAIRS))
            {
                stairs[0]++;
            }
        });
        assertTrue(stairs[0] >= 100, "ramp stairs: " + stairs[0]);
    }

    @Test
    void marketHasAPeddlerAndStalls()
    {
        final Job job = REGISTRY.jobs(PLAN, CiteRegistry.DECOR).stream().filter(j -> j.structure().id().equals(fr.kodistan.interregne.cite.place.Marche.ID)).findFirst().orElseThrow();
        final MemoryCanvas canvas = job.build(PLAN, TERRAIN);
        assertTrue(canvas.markers().stream().anyMatch(m -> m.kind() == Marker.Kind.PNJ && m.id().equals("colporteur")), "the peddler keeps his place on the crescent");
        // B2a: the crescent lost its row of stalls; the awnings are now those of the fountain's stalls, a 5 × 5 roof each
        // with its back row in planks (at least 15 awning blocks once the square is turned toward its door)
        final int stalls = PLAN.circulation.lotsOf(fr.kodistan.interregne.cite.place.Marche.STALLS).size();
        assertTrue(stalls > 0, "no stall around the fountain");
        final int[] awnings = {0};
        canvas.forEach((x, y, z, s) -> {
            if (s.is(Blocks.RED_WOOL) || s.is(Blocks.BLUE_WOOL) || s.is(Blocks.GREEN_WOOL) || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().startsWith("auvent"))
            {
                awnings[0]++;
            }
        });
        assertTrue(awnings[0] >= 15 * stalls, "awnings: " + awnings[0] + " for " + stalls + " stalls");
    }
}
