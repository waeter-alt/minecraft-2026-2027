package fr.kodistan.interregne.walls;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The free first wall: the town's flag (kept through a demolition and a restart, gone with the town), and what the gift
 * is worth at level 1 on flat ground for three typical walls, so its price for the game's economy stays in sight.
 */
class WallOfferTest
{
    private static final WallLevels.Level LEVEL = WallLevels.of(1);
    private static final WallLayout.Ground FLAT = (x, z) -> new Terrain.Probe(64, false, false, true);
    private static final WallLayout.Claim ALWAYS = (x, z) -> true;
    private static final String KEY = "minecraft:overworld|7";

    @Test
    void offerIsUsedOnceAndSurvivesARestart()
    {
        final WallRegistry registry = new WallRegistry();
        assertTrue(registry.firstWallOffered(KEY), "a town that never built a wall has its first one free");
        assertTrue(registry.useOffer(KEY));
        assertFalse(registry.useOffer(KEY), "used once");
        assertFalse(registry.firstWallOffered(KEY));
        assertTrue(registry.firstWallOffered("minecraft:overworld|8"), "the other towns keep theirs");
        final WallRegistry reloaded = WallRegistry.load(registry.save(new CompoundTag(), null), null);
        assertFalse(reloaded.firstWallOffered(KEY), "no wall left, but the gift stays used after a restart");
        assertTrue(reloaded.offersUsed().contains(KEY));
        reloaded.forget(KEY);
        assertTrue(reloaded.firstWallOffered(KEY), "a town founded later under the same id has its own");
    }

    @Test
    void aTownWithAWallAtLoadHasHadItsOffer()
    {
        final CompoundTag walls = new CompoundTag();
        walls.put(KEY, new CompoundTag());
        final CompoundTag tag = new CompoundTag();
        tag.put("walls", walls);
        final WallRegistry registry = WallRegistry.load(tag, null);
        assertFalse(registry.firstWallOffered(KEY));
        assertTrue(registry.offersUsed().contains(KEY));
    }

    private static WallLayout withGates(final List<WallTrace.Point> points, final boolean closed, final List<WallTrace.Point> hovers)
    {
        final List<WallTrace.Point> gates = new ArrayList<>();
        for (final WallTrace.Point hover : hovers)
        {
            final WallTrace.Point spot = WallLayout.of(points, closed, gates, LEVEL, FLAT, ALWAYS).gateSpot(hover, gates);
            assertNotNull(spot, "no gate fits near " + hover);
            gates.add(spot);
        }
        final WallLayout layout = WallLayout.of(points, closed, gates, LEVEL, FLAT, ALWAYS);
        assertEquals(0, layout.blocked(), "nothing red");
        return layout;
    }

    private static List<WallTrace.Point> square(final int side)
    {
        return List.of(new WallTrace.Point(0, 0), new WallTrace.Point(side, 0), new WallTrace.Point(side, side), new WallTrace.Point(0, side));
    }

    /** The shortest straight wall between two towers that takes a gate. */
    static int smallest()
    {
        for (int length = 2; length < 64; length++)
        {
            final List<WallTrace.Point> points = List.of(new WallTrace.Point(0, 0), new WallTrace.Point(length, 0));
            final WallTrace.Point spot = WallLayout.of(points, false, List.of(), LEVEL, FLAT, ALWAYS).gateSpot(new WallTrace.Point(length / 2, 0), List.of());
            if (spot != null && WallLayout.of(points, false, List.of(spot), LEVEL, FLAT, ALWAYS).blocked() == 0)
            {
                return length;
            }
        }
        throw new AssertionError("no straight wall takes a gate");
    }

    @Test
    void whatTheGiftIsWorth()
    {
        final int length = smallest();
        final long small = withGates(List.of(new WallTrace.Point(0, 0), new WallTrace.Point(length, 0)), false, List.of(new WallTrace.Point(length / 2, 0))).cost(LEVEL);
        final long medium = withGates(square(40), true, List.of(new WallTrace.Point(20, 0))).cost(LEVEL);
        // The starting territory is 11 chunks wide (Walls.COLONY_RADIUS): a wall along its edge, five gates
        final long large = withGates(square(160), true, List.of(new WallTrace.Point(80, 0), new WallTrace.Point(160, 80), new WallTrace.Point(80, 160),
          new WallTrace.Point(0, 80), new WallTrace.Point(40, 0))).cost(LEVEL);
        System.out.println("OFFRE longueur mini " + length + " : " + small + " ; carré 40, 1 porte : " + medium + " ; carré 160, 5 portes : " + large);
        assertEquals(15, length);
        assertEquals(40, small);
        assertEquals(322, medium);
        assertEquals(2126, large);
    }
}
