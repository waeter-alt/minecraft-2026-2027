package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The bridge of the south gate (plan item 31, 16 blocks wide, z 246 to 330): the lowered drawbridge that comes down from
 * the front gate of the barbican on two chains, then a stone bridge on arches over the river, climbing to the south
 * bank. Drawn in plan coordinates.
 */
public final class PontLevis implements CiteStructure
{
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int        Z0  = 246;
    private static final int        Z1  = 329;
    private static final int        X   = 7;

    /** Surface level of the drawbridge by z, from the barbican's level down to the bridge's. */
    private static int level(final int z)
    {
        if (z >= 254)
        {
            return z <= 300 ? 66 : 66 + Math.min(3, (z - 300) / 10);
        }
        return 70 - Math.min(4, (z - Z0 + 0) / 2);
    }

    @Override
    public boolean needsDoor()
    {
        return false;
    }

    @Override
    public int clearHeight()
    {
        return 0;
    }

    @Override
    public void build(final Site site)
    {
        final Canvas c = site.planCanvas();
        final Rempart r = Rempart.of(site);
        final long seed = 555;
        for (int z = Z0; z <= Z1; z++)
        {
            final int deck = level(z);
            final boolean wood = z < 254;
            // Period of 12 from z 254: a pier of three, then an arch of nine
            final int k = z - 254;
            final boolean pier = k >= 0 && Math.floorMod(k, 12) < 3;
            for (int x = -X; x <= X; x++)
            {
                final int g = r.ground.applyAsInt(x, z);
                final boolean water = g < 62;
                if (wood)
                {
                    drawbridge(c, x, z, deck);
                    continue;
                }
                // Under the deck
                for (int y = Math.min(g, deck - 3) - 2; y < deck - 1 + 1; y++)
                {
                    if (water && !pier && arch(z, k, y))
                    {
                        continue;
                    }
                    if (water && y < 62 && !pier)
                    {
                        continue;
                    }
                    final boolean face = Math.abs(x) >= X - 1 || water && pier;
                    c.set(x, y, z, face ? (y <= g + 1 ? Pierre.socle() : Pierre.face(seed, x, y, z, y - g)) : Pierre.core());
                }
                // The deck: carriageway and a dressed border
                c.set(x, deck, z, Math.abs(x) >= X - 1 || Math.abs(x) == 5 ? Pierre.course() : Palettes.PAVE.get());
                for (int y = deck + 1; y <= deck + 4; y++)
                {
                    c.set(x, y, z, AIR);
                }
                if (Math.abs(x) == X)
                {
                    rail(c, x, z, deck, seed);
                }
                // Where the drawbridge comes down onto the stone bridge: a half step, not a full block
                if (z > Z0 && level(z - 1) == deck + 1 && Math.abs(x) < X)
                {
                    c.set(x, deck + 1, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
                }
                // A step where the bridge climbs to the bank
                if (z < Z1 && level(z + 1) == deck + 1 && Math.abs(x) < X)
                {
                    c.set(x, deck + 1, z, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
                }
            }
        }
        chains(c);
    }

    /** Whether the elliptic arch of the span at offset k carves this level. */
    private static boolean arch(final int z, final int k, final int y)
    {
        final int p = Math.floorMod(k, 12) - 3;
        if (k < 0 || p < 0)
        {
            return false;
        }
        final double dz = (p - 4.0) / 4.6;
        final double dy = (y - 62.5) / 2.6;
        return dz * dz + dy * dy <= 1;
    }

    private static void drawbridge(final Canvas c, final int x, final int z, final int deck)
    {
        if (Math.abs(x) > 6)
        {
            // The side of the drawbridge's pit: nothing, the chains and the bridge's sides do the rest
            return;
        }
        final boolean edge = Math.abs(x) == 6 || Math.abs(x) == 5 && z % 2 == 0;
        c.set(x, deck, z, edge ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Math.floorMod(x, 2) == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
        // A beam under it every other block, tying it to the next
        if (z % 2 == 0)
        {
            c.set(x, deck - 1, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        for (int y = deck + 1; y <= deck + 4; y++)
        {
            c.set(x, y, z, AIR);
        }
        if (level(z + 1) == deck - 1 && z + 1 <= 253)
        {
            // Lower than its neighbour to the south: no step needed here; the neighbour north is higher
        }
        if (z > Z0 && level(z - 1) == deck + 1)
        {
            c.set(x, deck + 1, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }
    }

    private static void rail(final Canvas c, final int x, final int z, final int deck, final long seed)
    {
        final Direction out = x > 0 ? Direction.EAST : Direction.WEST;
        c.set(x, deck + 1, z, Pierre.face(seed, x, deck + 1, z, 8));
        final int cell = Math.floorMod(z, 6);
        c.set(x, deck + 2, z, cell == 0 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : cell == 3 ? Brush.pottedFlower(seed, x, deck + 2, z) : AIR);
        c.set(x, deck + 3, z, cell == 0 ? Blocks.LANTERN.defaultBlockState() : AIR);
        if (Math.floorMod(z, 24) == 12)
        {
            c.set(x, deck + 2, z, Pierre.BANNIERE.facing(out.getOpposite()));
        }
    }

    /** The two chains of the drawbridge, from the arch of the front gate to the bridge's end, as a stair of links. */
    private static void chains(final Canvas c)
    {
        for (final int side : new int[] {-1, 1})
        {
            final int x = side * 6;
            int y = 77;
            for (int z = Z0; z <= 253; z++)
            {
                c.set(x, y, z, Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
                if (z < 253)
                {
                    c.set(x, y - 1, z, Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
                    y--;
                }
            }
            // The chain ends on a post at the end of the planks
            for (int yy = 67; yy < y; yy++)
            {
                c.set(x, yy, 254, Blocks.DARK_OAK_FENCE.defaultBlockState());
            }
            c.set(x, y, 254, Blocks.CHAIN.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        }
    }
}
