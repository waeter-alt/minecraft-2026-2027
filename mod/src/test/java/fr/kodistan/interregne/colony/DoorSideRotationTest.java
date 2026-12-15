package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.api.RotationMirror;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * {@link DoorSide#rotate} turns the side as Structurize turns the blueprint, for the 8 RotationMirror: checked against
 * {@link RotationMirror#applyToPos} on the side's step, and on a small house whose blocks are turned and mirrored like
 * a placed ghost, then read again by {@link DoorSide#find}.
 */
class DoorSideRotationTest
{
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    @Test
    void rotateMatchesTheWayStructurizeMovesBlocks()
    {
        for (final RotationMirror rm : RotationMirror.values())
        {
            for (final Direction side : SIDES)
            {
                final BlockPos moved = rm.applyToPos(new BlockPos(side.getStepX(), 0, side.getStepZ()));
                assertEquals(side(moved.getX(), moved.getZ()), DoorSide.rotate(side, rm), rm + " " + side);
            }
        }
    }

    @Test
    void namedCases()
    {
        assertEquals(Direction.SOUTH, DoorSide.rotate(Direction.SOUTH, RotationMirror.NONE));
        assertEquals(Direction.WEST, DoorSide.rotate(Direction.SOUTH, RotationMirror.R90));
        assertEquals(Direction.NORTH, DoorSide.rotate(Direction.SOUTH, RotationMirror.R180));
        assertEquals(Direction.EAST, DoorSide.rotate(Direction.SOUTH, RotationMirror.R270));
        // Structurize's mirror is FRONT_BACK: east and west swap, north and south stay
        assertEquals(Direction.WEST, DoorSide.rotate(Direction.EAST, RotationMirror.MIR_NONE));
        assertEquals(Direction.SOUTH, DoorSide.rotate(Direction.SOUTH, RotationMirror.MIR_NONE));
    }

    @Test
    void aTurnedHouseKeepsItsDoorOnTheTurnedSide()
    {
        for (final boolean withDoor : new boolean[] {true, false})
        {
            final Grid house = house(withDoor);
            final DoorSide.Result unturned = DoorSide.find(house);
            assertNotNull(unturned);
            assertEquals(Direction.SOUTH, unturned.side());
            assertEquals(withDoor ? DoorSide.Rule.PORTE : DoorSide.Rule.PASSAGE, unturned.rule());
            for (final RotationMirror rm : RotationMirror.values())
            {
                final DoorSide.Result turned = DoorSide.find(house.transformed(rm));
                assertNotNull(turned, rm.toString());
                assertEquals(DoorSide.rotate(unturned.side(), rm), turned.side(), rm + (withDoor ? " with a door" : " open bay"));
            }
        }
    }

    @Test
    void aHutInTheOpenUsesItsFacing()
    {
        final Grid field = new Grid(9, 4, 9);
        for (int x = 0; x < 9; x++)
        {
            for (int z = 0; z < 9; z++)
            {
                field.set(x, 0, z, "minecraft:grass_block", null);
            }
        }
        field.set(4, 1, 4, "minecolonies:blockhutfisherman", "west");
        field.hut = new BlockPos(4, 1, 4);
        final DoorSide.Result found = DoorSide.find(field);
        assertNotNull(found);
        assertEquals(DoorSide.Rule.FACADE, found.rule());
        assertEquals(Direction.WEST, found.side());
    }

    @Test
    void aShutRoomHasNoSide()
    {
        final Grid room = house(true);
        room.set(5, 1, 8, "minecraft:oak_planks", null);
        room.set(5, 2, 8, "minecraft:oak_planks", null);
        assertEquals(null, DoorSide.find(room));
    }

    private static Direction side(final int dx, final int dz)
    {
        for (final Direction d : SIDES)
        {
            if (d.getStepX() == dx && d.getStepZ() == dz)
            {
                return d;
            }
        }
        throw new AssertionError(dx + "," + dz);
    }

    /**
     * An 11 x 6 x 11 box: a stone floor, a closed 7 x 7 room with a flat roof, the hut in the middle facing east (not
     * toward the door, as in many MineColonies plans), and a door, or a bare gap, in the middle of the south wall.
     */
    private static Grid house(final boolean withDoor)
    {
        final Grid g = new Grid(11, 6, 11);
        for (int x = 0; x < 11; x++)
        {
            for (int z = 0; z < 11; z++)
            {
                g.set(x, 0, z, "minecraft:stone", null);
            }
        }
        for (int x = 2; x <= 8; x++)
        {
            for (int z = 2; z <= 8; z++)
            {
                final boolean wall = x == 2 || x == 8 || z == 2 || z == 8;
                for (int y = 1; y <= 3; y++)
                {
                    if (wall)
                    {
                        g.set(x, y, z, "minecraft:oak_planks", null);
                    }
                }
                g.set(x, 4, z, "minecraft:oak_slab", null);
            }
        }
        g.set(5, 1, 8, withDoor ? "minecraft:oak_door" : "minecraft:air", withDoor ? "south" : null);
        g.set(5, 2, 8, withDoor ? "minecraft:oak_door" : "minecraft:air", withDoor ? "south" : null);
        if (withDoor)
        {
            g.half.put(g.index(5, 1, 8), "lower");
            g.half.put(g.index(5, 2, 8), "upper");
        }
        g.set(5, 1, 5, "minecolonies:blockhuttownhall", "east");
        g.hut = new BlockPos(5, 1, 5);
        return g;
    }

    /** A grid built block by block, with a facing and a door half per block. */
    private static final class Grid implements DoorSide.BlockGrid
    {
        final int sx;
        final int sy;
        final int sz;
        final String[] names;
        final Map<Integer, String> facing = new HashMap<>();
        final Map<Integer, String> half = new HashMap<>();
        BlockPos hut = BlockPos.ZERO;

        Grid(final int sx, final int sy, final int sz)
        {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.names = new String[sx * sy * sz];
            java.util.Arrays.fill(names, "minecraft:air");
        }

        int index(final int x, final int y, final int z)
        {
            return (y * sz + z) * sx + x;
        }

        void set(final int x, final int y, final int z, final String name, @Nullable final String face)
        {
            names[index(x, y, z)] = name;
            if (face != null)
            {
                facing.put(index(x, y, z), face);
            }
            else
            {
                facing.remove(index(x, y, z));
            }
        }

        /** The same blocks moved and their facings turned as Structurize places a turned, mirrored blueprint. */
        Grid transformed(final RotationMirror rm)
        {
            int minX = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (final int[] corner : new int[][] {{0, 0}, {sx - 1, 0}, {0, sz - 1}, {sx - 1, sz - 1}})
            {
                final BlockPos p = rm.applyToPos(new BlockPos(corner[0], 0, corner[1]));
                minX = Math.min(minX, p.getX());
                minZ = Math.min(minZ, p.getZ());
                maxX = Math.max(maxX, p.getX());
                maxZ = Math.max(maxZ, p.getZ());
            }
            final Grid out = new Grid(maxX - minX + 1, sy, maxZ - minZ + 1);
            for (int y = 0; y < sy; y++)
            {
                for (int z = 0; z < sz; z++)
                {
                    for (int x = 0; x < sx; x++)
                    {
                        final BlockPos p = rm.applyToPos(new BlockPos(x, y, z));
                        final int i = index(x, y, z);
                        final String face = facing.get(i);
                        String turned = null;
                        if (face != null)
                        {
                            // turned through applyToPos, not DoorSide.rotate: the house must not lean on what it checks
                            final Direction d = Direction.byName(face);
                            final BlockPos step = rm.applyToPos(new BlockPos(d.getStepX(), 0, d.getStepZ()));
                            turned = side(step.getX(), step.getZ()).getName();
                        }
                        out.set(p.getX() - minX, y, p.getZ() - minZ, names[i], turned);
                        if (half.containsKey(i))
                        {
                            out.half.put(out.index(p.getX() - minX, y, p.getZ() - minZ), half.get(i));
                        }
                    }
                }
            }
            final BlockPos h = rm.applyToPos(hut);
            out.hut = new BlockPos(h.getX() - minX, h.getY(), h.getZ() - minZ);
            return out;
        }

        @Override
        public int sizeX()
        {
            return sx;
        }

        @Override
        public int sizeY()
        {
            return sy;
        }

        @Override
        public int sizeZ()
        {
            return sz;
        }

        @Override
        public String name(final int x, final int y, final int z)
        {
            return names[index(x, y, z)];
        }

        @Nullable
        @Override
        public String property(final int x, final int y, final int z, final String key)
        {
            return switch (key)
            {
                case "facing" -> facing.get(index(x, y, z));
                case "half" -> half.get(index(x, y, z));
                default -> null;
            };
        }

        @Override
        public BlockPos hut()
        {
            return hut;
        }
    }
}
