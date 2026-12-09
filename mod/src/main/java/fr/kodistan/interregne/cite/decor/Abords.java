package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.CitePlan.Element;
import fr.kodistan.interregne.cite.build.Auvent;
import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * What surrounds the cathedral so that it is not a grey mass in a lawn: the forecourt in front of its door, with its flower
 * market and the flight of steps down to the great oak, and the churchyard behind its flank.
 */
public final class Abords
{
    private Abords()
    {
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static BlockState s(final net.minecraft.world.level.block.Block b)
    {
        return b.defaultBlockState();
    }

    private static BlockState slab(final net.minecraft.world.level.block.Block b, final boolean top)
    {
        return b.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    /**
     * The forecourt: a raised terrace of paving at the church's own level (84), as wide as the church and nine blocks deep,
     * the door's cream carpet leading to a flight of six steps that comes down to the lawn of the great oak. Flower beds
     * run along the church wall, benches and lamp posts stand on the paving, and in the east corner a flower market sets up its
     * two stalls. Whatever another plot already holds on the terrace (the group board) is left alone.
     */
    public static final class Parvis implements CiteStructure
    {
        public static final String ID = "parvis_eglise";

        /** The flight: local columns, centred on the door (the church's door is at 16.5 on the forecourt). */
        private static final int F0 = 14;
        private static final int F1 = 19;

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

        private static boolean taken(final Site site, final int lx, final int lz)
        {
            if (site.plan() == null)
            {
                return false;
            }
            for (final Element e : site.plan().elements)
            {
                if (e != site.element() && (e.kind().equals("batiment") || e.kind().equals("parcelle")) && e.shape().containsBlock(site.planX(lx, lz), site.planZ(lx, lz)))
                {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void build(final Site site)
        {
            final Canvas c = site.canvas();
            final int w = site.width();
            final int d = site.depth();
            final int g = site.y();
            final long seed = site.seed();
            final boolean[][] free = new boolean[w][d];
            for (int lx = 0; lx < w; lx++)
            {
                for (int lz = 0; lz < d; lz++)
                {
                    free[lx][lz] = site.inside(lx, lz) && !taken(site, lx, lz);
                }
            }
            for (int lx = 0; lx < w; lx++)
            {
                for (int lz = 0; lz < d; lz++)
                {
                    if (!free[lx][lz])
                    {
                        continue;
                    }
                    final boolean flight = lx >= F0 && lx <= F1 && lz >= 3;
                    final boolean cheek = (lx == F0 - 1 || lx == F1 + 1) && lz >= 3;
                    if (flight)
                    {
                        final int step = lz - 3;
                        final int top = step <= 2 ? g - step : g - 3;
                        c.clear(lx, top + 1, lz, lx, g + 4, lz);
                        for (int y = top - 1; y >= g - 4; y--)
                        {
                            c.set(lx, y, lz, s(Blocks.STONE_BRICKS));
                        }
                        c.set(lx, top, lz, step <= 2 ? s(Blocks.STONE_BRICK_STAIRS).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH) : paving(lx, lz));
                        continue;
                    }
                    c.set(lx, g, lz, paving(lx, lz));
                    final boolean lip = lz == d - 1 || cheek || lx == 0 || lx == w - 1 || (lz >= 3 && (lx == F0 - 1 || lx == F1 + 1));
                    if (lip)
                    {
                        // The foot of the terrace is dressed so that its side reads as a wall, not as bare earth
                        for (int y = g - 1; y >= g - 4; y--)
                        {
                            c.set(lx, y, lz, s(y == g - 1 ? Blocks.STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS));
                        }
                    }
                }
            }
            // The cream carpet from the door to the flight
            for (int lx = F0 + 1; lx <= F1 - 1; lx++)
            {
                for (int lz = 0; lz < 3; lz++)
                {
                    if (free[lx][lz])
                    {
                        c.set(lx, g, lz, s(lz == 1 && (lx == F0 + 2 || lx == F1 - 2) ? Blocks.CHISELED_SANDSTONE : Blocks.SMOOTH_SANDSTONE));
                    }
                }
            }
            // The balustrade round the terrace's south lip and along the flight's cheeks, a lantern on each post
            for (int lx = 0; lx < w; lx++)
            {
                for (int lz = 3; lz < d; lz++)
                {
                    final boolean cheek = (lx == F0 - 1 || lx == F1 + 1);
                    final boolean edge = lz == d - 1 && (lx < F0 - 1 || lx > F1 + 1);
                    if (!free[lx][lz] || !(cheek || edge))
                    {
                        continue;
                    }
                    c.set(lx, g + 1, lz, s(Blocks.STONE_BRICK_WALL));
                    final boolean post = cheek ? lz == 3 || lz == d - 1 : lx % 6 == 2;
                    if (post)
                    {
                        c.set(lx, g + 2, lz, s(Blocks.STONE_BRICK_WALL));
                        c.set(lx, g + 3, lz, Mats.LANTERNE_RUE.get());
                    }
                }
            }
            // Flower beds along the church wall, either side of the door, with a hedge on their open ends
            for (int lz = 0; lz < 2; lz++)
            {
                for (final int[] run : new int[][] {{2, 11}, {22, 28}})
                {
                    for (int lx = run[0]; lx <= run[1]; lx++)
                    {
                        if (!free[lx][lz])
                        {
                            continue;
                        }
                        c.set(lx, g, lz, s(Blocks.GRASS_BLOCK));
                        final boolean end = lx == run[0] || lx == run[1];
                        c.set(lx, g + 1, lz, end || lz == 1 && (lx + 1) % 4 == 0 ? Mats.HAIE.get() : Brush.flower(seed, lx, g + 1, lz));
                    }
                }
            }
            // Benches facing the lawn, their backs to the church, and lamp posts
            for (final int lx : new int[] {5, 8})
            {
                if (free[lx][2])
                {
                    c.set(lx, g + 1, 2, Mats.BANC.facing(Direction.NORTH));
                }
            }
            for (final int[] p : new int[][] {{12, 2}, {21, 2}, {1, 2}})
            {
                if (free[p[0]][p[1]])
                {
                    Lampadaires.lamp(c, p[0], g, p[1]);
                }
            }
            stall(c, site, free, 22, 3, g, "rouge", "fleuriste", "passante");
            stall(c, site, free, 26, 3, g, "vert", "primeurs", "bourgeois");
            site.animal(10, g + 1, 2, "minecraft:cat", "chat-parvis");
        }

        private static BlockState paving(final int lx, final int lz)
        {
            // Slabs in two tones laid in two-block squares, so the terrace reads as flagstones and not as a plain grey floor
            return ((lx / 2 + lz / 2) & 1) == 0 ? Mats.PAVE_PLACE.get() : Mats.PAVE_B.get();
        }

        /**
         * A stall of four posts, a striped awning of colour {@code couleur} (sloped over the seller, flat over the counter
         * and the front, Duncan's point 17), a counter of barrels with potted flowers, and its seller behind.
         */
        private static void stall(final Canvas c, final Site site, final boolean[][] free, final int x0, final int z0, final int g, final String couleur, final String who,
          final String vendor)
        {
            for (int x = x0; x < x0 + 3; x++)
            {
                for (int z = z0; z < z0 + 2; z++)
                {
                    if (!free[x][z])
                    {
                        return;
                    }
                }
            }
            for (final int x : new int[] {x0 - 1, x0 + 3})
            {
                for (final int z : new int[] {z0, z0 + 1})
                {
                    if (free[x][z])
                    {
                        for (int y = g + 1; y <= g + 3; y++)
                        {
                            c.set(x, y, z, Palettes.RAMBARDE.get());
                        }
                    }
                }
            }
            final BlockState sloped = Auvent.incline(couleur).facing(Direction.SOUTH);
            final BlockState flat = Auvent.droit(couleur).facing(Direction.SOUTH);
            for (int x = x0 - 1; x <= x0 + 3; x++)
            {
                for (int z = z0; z <= z0 + 2; z++)
                {
                    if (free[x][Math.min(z, free[x].length - 1)])
                    {
                        c.set(x, g + 4, z, z == z0 ? sloped : flat);
                    }
                }
            }
            for (int x = x0; x < x0 + 3; x++)
            {
                c.set(x, g + 1, z0 + 1, s(Blocks.BARREL));
                c.set(x, g + 2, z0 + 1, Brush.pottedFlower(site.seed(), x, g + 2, z0 + 1));
            }
            c.set(x0 + 1, g + 3, z0, s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
            site.figurant(x0 + 1, g + 1, z0, Direction.SOUTH, vendor, who);
        }
    }

    /** A slim dark cypress: a trunk of two logs, then a tapering spindle of spruce leaves, five blocks tall and three wide at most. */
    private static void cypress(final Canvas c, final int x, final int g, final int z)
    {
        final BlockState leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        c.set(x, g + 1, z, s(Blocks.SPRUCE_LOG));
        c.set(x, g + 2, z, s(Blocks.SPRUCE_LOG));
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                if (Math.abs(dx) + Math.abs(dz) < 2)
                {
                    c.set(x + dx, g + 3, z + dz, leaves);
                    c.set(x + dx, g + 4, z + dz, leaves);
                }
            }
        }
        for (int y = g + 5; y <= g + 7; y++)
        {
            c.set(x, y, z, leaves);
        }
        c.set(x + 1, g + 5, z, leaves);
        c.set(x - 1, g + 5, z, leaves);
        c.set(x, g + 5, z + 1, leaves);
        c.set(x, g + 5, z - 1, leaves);
        c.set(x, g + 8, z, leaves);
    }

    /**
     * The churchyard behind the church's flank: a low fence with a gate on the lawn side, three rows of graves (a mound of
     * earth, a headstone, a flower at the foot), a stone cross at the back, two cypresses, lanterns at the gate, and a black
     * cat that keeps watch.
     */
    public static final class Cimetiere extends Coin
    {
        public static final String ID = "cimetiere_du_clocher";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int i = 0; i < w; i++)
            {
                for (final int[] e : new int[][] {{i, 0}, {0, i}, {w - 1, i}, {i, w - 1}})
                {
                    if (!site.inside(e[0], e[1]) || (e[1] == w - 1 && Math.abs(e[0] - m) <= 1))
                    {
                        continue;
                    }
                    c.set(e[0], g + 1, e[1], i % 4 == 2 ? Mats.FEUILLES_AZALEE.get() : Mats.HAIE.get());
                }
            }
            // A gravel path from the gate to the cross, between the graves
            for (int z = 1; z < w - 1; z++)
            {
                c.set(m, g, z, s(Blocks.GRAVEL));
            }
            for (int row = 0; row < 3; row++)
            {
                final int z = 2 + row * 2;
                for (final int x : new int[] {m - 2, m + 2})
                {
                    // A mound, a headstone at its head (one of three is a small cross), a flower at its foot
                    c.set(x, g, z, s(Blocks.COARSE_DIRT));
                    c.set(x, g, z + 1, s(Blocks.COARSE_DIRT));
                    final boolean cross = (row + (x > m ? 1 : 0)) % 3 == 1;
                    c.set(x, g + 1, z, s(Blocks.COBBLED_DEEPSLATE_WALL));
                    if (cross)
                    {
                        c.set(x, g + 2, z, s(Blocks.COBBLED_DEEPSLATE_WALL));
                    }
                    c.set(x, g + 1, z + 1, Brush.pottedFlower(seed, x, g + 1, z + 1));
                }
            }
            // The cross at the back of the path
            c.set(m, g + 1, 1, s(Blocks.STONE_BRICKS));
            for (int y = g + 2; y <= g + 4; y++)
            {
                c.set(m, y, 1, s(Blocks.POLISHED_ANDESITE));
            }
            c.set(m - 1, g + 4, 1, s(Blocks.POLISHED_ANDESITE_SLAB));
            c.set(m + 1, g + 4, 1, s(Blocks.POLISHED_ANDESITE_SLAB));
            // Cypresses at the back corners, lanterns at the gate
            cypress(c, 2, g, 2);
            cypress(c, w - 3, g, 2);
            for (final int x : new int[] {m - 2, m + 2})
            {
                c.set(x, g + 1, w - 1, s(Blocks.STONE_BRICK_WALL));
                c.set(x, g + 2, w - 1, s(Blocks.STONE_BRICK_WALL));
                c.set(x, g + 3, w - 1, Mats.LANTERNE_RUE.get());
            }
            c.set(m - 3, g + 1, m + 1, Mats.BANC.facing(Direction.WEST));
            site.animal(m + 1, g + 1, m + 2, "minecraft:cat", "chat-cimetiere");
        }
    }
}
