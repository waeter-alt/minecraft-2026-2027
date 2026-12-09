package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Frame;
import fr.kodistan.interregne.cite.build.LocalCanvas;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The city's doors in the real game (conception B2b §9.2): a door laid by {@link Brush#door} in a wall facing the street
 * has its closed leaf on the street side of its cell and opens inward when a player uses it, also in a building's frame
 * turned toward another street; a pair laid by {@link Brush#doubleDoor} has its hinges on the pair's outer edges. This
 * calibrates the JUnit check {@code CiteDoorsTest.doorsOpenInward} on the game's own door shapes.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PortesTests
{
    /** The thickness of a closed door leaf, as a fraction of its cell. */
    private static final double LEAF = 3.0 / 16.0;

    private PortesTests()
    {
    }

    /** A wall facing south at z = 2, a door in it laid for the street on the south; a player on the street opens it. */
    @GameTest(template = "empty")
    public static void doorClosedOnTheStreetSideOpensInward(final GameTestHelper helper)
    {
        final Canvas c = canvas(helper);
        wall(c, 0, 4, 2);
        Brush.door(c, 2, 1, 2, Direction.SOUTH, Mat.of(Blocks.SPRUCE_DOOR), false);
        final BlockPos door = new BlockPos(2, 1, 2);
        final AABB closed = shape(helper, door);
        if (closed.minZ < 1 - LEAF - 1e-6)
        {
            throw new GameTestAssertException("closed door laid for a street on the south should fill the south slice of its cell, it fills " + closed);
        }
        final Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 1, 3.5)));
        helper.useBlock(door, player);
        final BlockState opened = helper.getBlockState(door);
        if (!opened.getValue(DoorBlock.OPEN))
        {
            throw new GameTestAssertException("the door did not open when the player used it");
        }
        final AABB open = shape(helper, door);
        if (open.maxZ - open.minZ < 1 - 1e-6 || open.maxX - open.minX > LEAF + 1e-6)
        {
            throw new GameTestAssertException("the open door should lie against a side wall across the whole cell, it fills " + open);
        }
        helper.succeed();
    }

    /**
     * The same door in a building frame turned east (its street on the east), as the city lays it through
     * {@link LocalCanvas}: the closed leaf is on the east side.
     */
    @GameTest(template = "empty")
    public static void turnedFrameKeepsTheLeafOnTheStreetSide(final GameTestHelper helper)
    {
        // A 5 × 3 building, front at local z = 2, laid on the cells x 0..2, z 0..4 facing east: local (2, 2) -> world x 2
        final Canvas c = new LocalCanvas(canvas(helper), Frame.onto(0, 0, 5, 3, Direction.EAST));
        wall(c, 0, 4, 2);
        Brush.door(c, 2, 1, 2, Direction.SOUTH, Mat.of(Blocks.SPRUCE_DOOR), false);
        BlockPos door = null;
        for (int x = 0; x <= 4 && door == null; x++)
        {
            for (int z = 0; z <= 4 && door == null; z++)
            {
                final BlockPos p = new BlockPos(x, 1, z);
                if (helper.getBlockState(p).getBlock() instanceof DoorBlock)
                {
                    door = p;
                }
            }
        }
        if (door == null)
        {
            throw new GameTestAssertException("no door laid through the turned frame");
        }
        final AABB closed = shape(helper, door);
        if (closed.minX < 1 - LEAF - 1e-6)
        {
            throw new GameTestAssertException("in a frame turned east, the closed leaf should fill the east slice of its cell, it fills " + closed + " at " + door);
        }
        helper.succeed();
    }

    /** A pair laid by {@link Brush#doubleDoor} in a wall facing south: the west leaf hinged west, the east leaf hinged east. */
    @GameTest(template = "empty")
    public static void doubleDoorHingesOnTheOuterEdges(final GameTestHelper helper)
    {
        final Canvas c = canvas(helper);
        wall(c, 0, 4, 2);
        Brush.doubleDoor(c, 1, 1, 2, Direction.SOUTH, Mat.of(Blocks.SPRUCE_DOOR));
        final AABB west = openShape(helper, new BlockPos(1, 1, 2));
        final AABB east = openShape(helper, new BlockPos(2, 1, 2));
        if (west.maxX > LEAF + 1e-6)
        {
            throw new GameTestAssertException("the west leaf should swing against the west edge (hinge west), it lies in " + west);
        }
        if (east.minX < 1 - LEAF - 1e-6)
        {
            throw new GameTestAssertException("the east leaf should swing against the east edge (hinge east), it lies in " + east);
        }
        helper.succeed();
    }

    /**
     * Reproduction of Duncan's captures 03 and 04 (B2b §9.3 step 1): the pair the plot gates lay ({@code Portail.gate},
     * {@code Brush.door(..., Direction.SOUTH, door, leaves == 2 && i == 0)}: right hinge on the west leaf only) swings
     * both leaves against the middle of the pair, the hinges in the middle and the handles on the edges, the mirror of a
     * vanilla double door. Their closed leaves are on the street side all the same: the pair is mounted backwards, it
     * does not open outward.
     */
    @GameTest(template = "empty")
    public static void gatePairHasItsHingesInTheMiddle(final GameTestHelper helper)
    {
        final Canvas c = canvas(helper);
        wall(c, 0, 4, 2);
        Brush.door(c, 1, 1, 2, Direction.SOUTH, Mat.of(Blocks.SPRUCE_DOOR), true);
        Brush.door(c, 2, 1, 2, Direction.SOUTH, Mat.of(Blocks.SPRUCE_DOOR), false);
        for (final BlockPos leaf : new BlockPos[] {new BlockPos(1, 1, 2), new BlockPos(2, 1, 2)})
        {
            if (shape(helper, leaf).minZ < 1 - LEAF - 1e-6)
            {
                throw new GameTestAssertException("a gate leaf should be closed on the street side (south), it fills " + shape(helper, leaf) + " at " + leaf);
            }
        }
        final AABB west = openShape(helper, new BlockPos(1, 1, 2));
        final AABB east = openShape(helper, new BlockPos(2, 1, 2));
        if (west.minX < 1 - LEAF - 1e-6 || east.maxX > LEAF + 1e-6)
        {
            throw new GameTestAssertException("the gate pair should swing against the middle (hinges in the middle): west leaf " + west + ", east leaf " + east);
        }
        helper.succeed();
    }

    private static Canvas canvas(final GameTestHelper helper)
    {
        final BlockPos o = helper.absolutePos(BlockPos.ZERO);
        return new WorldCanvas(helper.getLevel(), o.getX(), o.getY(), o.getZ());
    }

    /** A floor at y 0 and a stone wall at z, x from x0 to x1, two blocks high. */
    private static void wall(final Canvas c, final int x0, final int x1, final int z)
    {
        for (int x = x0; x <= x1; x++)
        {
            for (int zz = 0; zz <= 4; zz++)
            {
                c.set(x, 0, zz, Blocks.STONE.defaultBlockState());
            }
            c.set(x, 1, z, Blocks.STONE_BRICKS.defaultBlockState());
            c.set(x, 2, z, Blocks.STONE_BRICKS.defaultBlockState());
        }
    }

    private static AABB shape(final GameTestHelper helper, final BlockPos pos)
    {
        return helper.getBlockState(pos).getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty()).bounds();
    }

    private static AABB openShape(final GameTestHelper helper, final BlockPos pos)
    {
        final BlockState s = helper.getBlockState(pos);
        if (!(s.getBlock() instanceof DoorBlock))
        {
            throw new GameTestAssertException("no door at " + pos);
        }
        return s.setValue(DoorBlock.OPEN, true).getShape(helper.getLevel(), helper.absolutePos(pos), CollisionContext.empty()).bounds();
    }
}
