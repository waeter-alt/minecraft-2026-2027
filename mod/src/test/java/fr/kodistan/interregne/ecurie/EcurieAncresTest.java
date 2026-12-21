package fr.kodistan.interregne.ecurie;

import com.ldtteam.structurize.api.RotationMirror;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The places of the player's horses in the stables (data/interregne/ecurie_ancres.json, written by
 * tools/gen_ecurie_blueprints.py): one per rank in the order of the places, on the straw of a box that opens with its
 * place, and carried into the world like the posed hut whatever its rotation and mirror.
 */
class EcurieAncresTest
{
    private static final List<String> RANGS = List.of("A_ouest", "A_est", "B_ouest", "B_est", "B5", "B6", "B7", "B8");
    private static final String STRAW = "minecraft:yellow_carpet";
    private static final double EPS = 1e-6;

    private static BlockPos cell(final Vec3 p)
    {
        return BlockPos.containing(p);
    }

    @Test
    void eightRanksInTheOrderOfThePlaces()
    {
        final List<EcurieAncres.Ancre> rangs = EcurieAncres.rangs();
        assertEquals(Ecuries.PLACES_MAX, rangs.size(), "one place per rank");
        for (int r = 0; r < rangs.size(); r++)
        {
            final EcurieAncres.Ancre a = rangs.get(r);
            assertEquals(r, a.rang(), "rank " + r);
            assertEquals(RANGS.get(r), a.box(), "rank " + r + ": its box");
            assertEquals(Math.max(1, Ecuries.niveauPlace(r)), a.niveau(), "rank " + r + ": the level that opens it");
        }
        final EcurieAncres.Ancre sortie = EcurieAncres.sortie();
        assertNotNull(sortie, "no exit point");
        assertEquals(new BlockPos(0, 0, -9), cell(sortie.pos()), "the exit is the middle of the forecourt");
    }

    /** At the level that opens the place, straw under the horse; at the level before, no box there yet. */
    @Test
    void everyPlaceIsOnTheStrawOfABoxThatOpensWithIt() throws Exception
    {
        final List<String> wrong = new ArrayList<>();
        for (final EcurieAncres.Ancre a : EcurieAncres.rangs())
        {
            final int level = Math.max(1, Ecuries.niveauPlace(a.rang()));
            final BlockPos c = cell(a.pos());
            final String here = EcurieBlueprintTest.Plan.load(level).fromHut(c.getX(), c.getY(), c.getZ());
            if (!here.equals(STRAW))
            {
                wrong.add("rank " + a.rang() + " (" + a.box() + "), level " + level + ": " + here + " at " + c.toShortString());
            }
            for (int above = 1; above <= 2; above++)
            {
                final String over = EcurieBlueprintTest.Plan.load(level).fromHut(c.getX(), c.getY() + above, c.getZ());
                if (!over.endsWith(":air"))
                {
                    wrong.add("rank " + a.rang() + " (" + a.box() + "), level " + level + ": " + over + " over the horse");
                }
            }
            if (level > 1)
            {
                final String before = EcurieBlueprintTest.Plan.load(level - 1).fromHut(c.getX(), c.getY(), c.getZ());
                if (before.equals(STRAW))
                {
                    wrong.add("rank " + a.rang() + " (" + a.box() + "): a box already at level " + (level - 1));
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** For the 8 ways a hut can be posed, a place lands where Structurize puts its cell, its head the way it turned. */
    @Test
    void placesTurnAndMirrorLikeTheHut()
    {
        final BlockPos hut = new BlockPos(101, 64, -37);
        final List<EcurieAncres.Ancre> all = new ArrayList<>(EcurieAncres.rangs());
        all.add(EcurieAncres.sortie());
        for (final RotationMirror rm : RotationMirror.values())
        {
            for (final EcurieAncres.Ancre a : all)
            {
                final String what = rm + ", " + (a.rang() < 0 ? "exit" : "rank " + a.rang());
                final BlockPos c = cell(a.pos());
                final EcurieAncres.Pose pose = EcurieAncres.monde(hut, rm, a);
                final BlockPos expected = hut.offset(rm.applyToPos(c));
                assertEquals(expected, cell(pose.pos()), what + ": cell");
                // the place keeps its spot inside the cell: the centre of the cell stays the centre
                final Vec3 centre = Vec3.atBottomCenterOf(c).add(0, a.pos().y - c.getY(), 0);
                final EcurieAncres.Pose pc = EcurieAncres.monde(hut, rm, new EcurieAncres.Ancre(a.rang(), a.box(), a.niveau(), centre, a.lacet()));
                final Vec3 want = Vec3.atBottomCenterOf(expected).add(0, a.pos().y - c.getY(), 0);
                assertEquals(0, pc.pos().distanceTo(want), EPS, what + ": centre of the cell");
                final BlockPos facing = rm.applyToPos(new BlockPos(Direction.fromYRot(a.lacet()).getNormal()));
                assertEquals(facing, new BlockPos(Direction.fromYRot(pose.lacet()).getNormal()), what + ": where the head points");
            }
        }
    }
}
