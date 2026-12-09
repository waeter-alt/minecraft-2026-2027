package fr.kodistan.interregne.cite.decor;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The gardens: the formal French garden, the orchard, the lily pond under its willow, the flowering pergola and the great
 * tree hung with lanterns.
 */
public final class Jardins
{
    private Jardins()
    {
    }

    /**
     * A formal garden: four box-hedged beds with clipped topiary around a round pool, gravel paths, gates and urns.
     */
    public static final class JardinFrancais extends Coin
    {
        @Override
        protected boolean lush()
        {
            return true;
        }

        public static final String ID = "jardin_francais";

        private static final BlockState[][] BEDS = {
          {Blocks.RED_TULIP.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState()},
          {Blocks.ALLIUM.defaultBlockState(), Blocks.LILY_OF_THE_VALLEY.defaultBlockState()},
          {Blocks.CORNFLOWER.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState()},
          {Blocks.ORANGE_TULIP.defaultBlockState(), Blocks.DANDELION.defaultBlockState()}};

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            // Paths: a cross and a ring around the pool
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    if (Math.abs(x - m) <= 1 || Math.abs(z - m) <= 1)
                    {
                        c.set(x, g, z, Brush.noise(seed, x, g, z) < 0.25 ? s(Blocks.COARSE_DIRT) : s(Blocks.DIRT_PATH));
                    }
                }
            }
            // The pool: a stone rim, water a block down
            for (int x = m - 4; x <= m + 4; x++)
            {
                for (int z = m - 4; z <= m + 4; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 3.5)
                    {
                        c.set(x, g, z, r <= 2.5 ? s(Blocks.WATER) : Palettes.PIERRE.get());
                        if (r <= 2.5)
                        {
                            c.set(x, g - 1, z, Palettes.PIERRE.get());
                        }
                        else
                        {
                            c.set(x, g + 1, z, Palettes.PIERRE_USEE.get());
                        }
                    }
                }
            }
            for (int y = g + 1; y <= g + 3; y++)
            {
                c.set(m, y, m, y == g + 2 ? s(Blocks.CHISELED_STONE_BRICKS) : Palettes.PIERRE.get());
            }
            c.set(m, g + 4, m, s(Blocks.LANTERN));
            // Four beds, one per quarter
            final int[][] centres = {{4, 4}, {w - 5, 4}, {4, w - 5}, {w - 5, w - 5}};
            for (int q = 0; q < 4; q++)
            {
                final int bx = centres[q][0];
                final int bz = centres[q][1];
                for (int dx = -3; dx <= 3; dx++)
                {
                    for (int dz = -3; dz <= 3; dz++)
                    {
                        final int x = bx + dx;
                        final int z = bz + dz;
                        final int ring = Math.max(Math.abs(dx), Math.abs(dz));
                        if (ring == 3)
                        {
                            c.set(x, g + 1, z, Mats.HAIE.get());
                        }
                        else if (ring == 2)
                        {
                            c.set(x, g + 1, z, BEDS[q][(dx + dz) % 2 == 0 ? 0 : 1]);
                        }
                        else if (ring == 1)
                        {
                            c.set(x, g + 1, z, Mats.HAIE.get());
                            if (dx == 0 && dz == 0)
                            {
                                c.set(x, g + 2, z, Mats.HAIE.get());
                            }
                        }
                        else
                        {
                            c.set(x, g + 1, z, Mats.HAIE.get());
                            c.set(x, g + 2, z, Mats.HAIE.get());
                            c.set(x, g + 3, z, Mats.FEUILLES_AZALEE.get());
                        }
                    }
                }
            }
            // Gates at both ends of the long path, benches at the other two, urns round the pool
            for (final int end : new int[] {0, w - 1})
            {
                for (final int side : new int[] {m - 2, m + 2})
                {
                    for (int y = g + 1; y <= g + 3; y++)
                    {
                        c.set(side, y, end, Palettes.RAMBARDE.get());
                    }
                }
                for (int x = m - 2; x <= m + 2; x++)
                {
                    c.set(x, g + 4, end, Mats.FEUILLES_AZALEE.get());
                }
                c.set(m, g + 3, end, s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
            }
            c.set(1, g + 1, m, Mats.BANC.facing(Direction.EAST));
            c.set(w - 2, g + 1, m, Mats.BANC.facing(Direction.WEST));
            for (final int[] u : new int[][] {{m - 5, m + 1}, {m + 5, m + 1}, {m + 1, m - 5}, {m + 1, m + 5}})
            {
                c.set(u[0], g + 1, u[1], Palettes.PIERRE.get());
                c.set(u[0], g + 2, u[1], Brush.pottedFlower(seed, u[0], g + 2, u[1]));
            }
        }
    }

    /**
     * An orchard: three rows of blossoming trees, a scarecrow in the middle, beehives, crates of apples, hay, a low fence.
     */
    public static final class Verger extends Coin
    {
        public static final String ID = "verger";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final boolean edge = x == 0 || z == 0 || x == w - 1 || z == w - 1;
                    final boolean gate = z == w - 1 && Math.abs(x - m) <= 1;
                    if (edge && !gate)
                    {
                        c.set(x, g + 1, z, Palettes.RAMBARDE.get());
                    }
                    else if (!edge)
                    {
                        flower(c, x, g, z, seed, 6);
                    }
                }
            }
            for (int x = m - 1; x <= m + 1; x++)
            {
                for (int z = m; z < w; z++)
                {
                    c.set(x, g, z, s(Blocks.DIRT_PATH));
                }
            }
            for (final int tx : new int[] {3, m, w - 4})
            {
                for (final int tz : new int[] {3, m, w - 4})
                {
                    if (tx == m && tz == m)
                    {
                        scarecrow(c, g, tx, tz);
                    }
                    else
                    {
                        Trees.blossom(c, tx, g, tz, seed + tx * 31 + tz);
                    }
                }
            }
            c.set(m - 2, g + 1, m + 1, Mats.CAISSE_POMMES.get());
            c.set(m + 2, g + 1, m + 2, Mats.CAISSE_POMMES.get());
            c.set(m + 2, g + 2, m + 2, Mats.CAISSE_POMMES.get());
            c.set(1, g + 1, 1, s(Blocks.HAY_BLOCK));
            c.set(1, g + 1, 2, s(Blocks.HAY_BLOCK));
            c.set(1, g + 2, 1, s(Blocks.HAY_BLOCK));
            c.set(w - 2, g + 1, 1, s(Blocks.HAY_BLOCK));
            for (final int hz : new int[] {m - 1, m + 1})
            {
                c.set(w - 2, g + 1, hz, Palettes.RAMBARDE.get());
                c.set(w - 2, g + 2, hz, s(Blocks.BEEHIVE).setValue(BeehiveBlock.FACING, Direction.WEST));
            }
            c.set(m + 1, g + 1, w - 2, s(Blocks.BARREL));
            c.set(m - 1, g + 1, w - 2, Brush.pottedFlower(seed, m - 1, g + 1, w - 2));
        }

        private static void scarecrow(final Canvas c, final int g, final int x, final int z)
        {
            for (int y = g + 1; y <= g + 3; y++)
            {
                c.set(x, y, z, Palettes.RAMBARDE.get());
            }
            c.set(x - 1, g + 3, z, Palettes.RAMBARDE.get());
            c.set(x + 1, g + 3, z, Palettes.RAMBARDE.get());
            c.set(x, g + 2, z + 0, s(Blocks.HAY_BLOCK));
            c.set(x, g + 4, z, s(Blocks.CARVED_PUMPKIN).setValue(net.minecraft.world.level.block.CarvedPumpkinBlock.FACING, Direction.SOUTH));
        }
    }

    /**
     * A little pond with lily pads under a weeping willow: a stone rim, reeds, stepping stones, a bench, a frog.
     */
    public static final class Bassin extends Coin
    {
        public static final String ID = "bassin_nenuphars";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            // The willow stands east of the pond, away from the plot's west edge: that edge runs along the great stair
            final int tx = w - 5;
            final int px = m - 2;
            final int pz = m;
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double dx = x - px;
                    final double dz = z - pz;
                    final double r = Math.hypot(dx, dz);
                    final double a = Math.atan2(dz, dx);
                    final double radius = 4.3 + 0.9 * Math.sin(2 * a + 0.7) + 0.5 * Math.sin(3 * a + 2.0);
                    if (r <= radius)
                    {
                        c.set(x, g, z, s(Blocks.WATER));
                        c.set(x, g - 1, z, r <= radius - 2 ? s(Blocks.WATER) : s(Blocks.CLAY));
                        if (r <= radius - 2)
                        {
                            c.set(x, g - 2, z, s(Blocks.CLAY));
                        }
                        if (Brush.noise(seed, x, g, z) < 0.27)
                        {
                            c.set(x, g + 1, z, s(Blocks.LILY_PAD));
                        }
                    }
                    else if (r <= radius + 1.1)
                    {
                        final double n = Brush.noise(seed, x, g, z);
                        if (n < 0.45)
                        {
                            c.set(x, g, z, s(Blocks.MOSSY_COBBLESTONE));
                            if (n < 0.12)
                            {
                                c.set(x, g + 1, z, s(Blocks.MOSSY_COBBLESTONE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                            }
                        }
                        else if (n < 0.62)
                        {
                            c.set(x, g + 1, z, s(Blocks.SUGAR_CANE));
                            c.set(x, g + 2, z, s(Blocks.SUGAR_CANE));
                        }
                        else if (n < 0.8)
                        {
                            c.set(x, g + 1, z, s(Blocks.SHORT_GRASS));
                        }
                    }
                    else if (r > radius + 1.1 && x > 0 && z > 0 && x < w - 1 && z < w - 1)
                    {
                        flower(c, x, g, z, seed, 5);
                    }
                }
            }
            // Stepping stones across the middle
            for (int i = 0; i < 5; i++)
            {
                final int x = px - 3 + i * 2 - 0;
                final int z = pz + (i % 2 == 0 ? 0 : 1);
                c.set(x, g + 1, z, s(Blocks.STONE_BRICK_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (i == 2)
                {
                    c.set(x, g + 2, z, s(Blocks.LANTERN));
                }
            }
            Trees.willow(c, tx, g, m, seed);
            c.set(tx - 1, g + 1, m + 3, Mats.BANC.facing(Direction.WEST));
            c.set(tx - 1, g + 1, m - 3, s(Blocks.MOSSY_COBBLESTONE));
            c.set(tx - 1, g + 2, m - 3, Brush.pottedFlower(seed, tx - 1, g + 2, m - 3));
            site.animal(px - 2, g + 1, pz + 1, "minecraft:frog", "grenouille");
        }
    }

    /**
     * A covered walk of posts and beams under a roof of flowering leaves, with hanging lanterns and vines, benches and
     * flower beds either side.
     */
    public static final class Tonnelle extends Coin
    {
        public static final String ID = "tonnelle_fleurie";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            final boolean cherry = seed % 2 == 0;
            final BlockState leaves = cherry ? Mats.FEUILLES_CERISIER.get() : Mats.FEUILLES_AZALEE.get();
            for (int z = 1; z < w - 1; z++)
            {
                for (int x = m - 1; x <= m + 1; x++)
                {
                    c.set(x, g, z, s(Blocks.DIRT_PATH));
                }
            }
            for (int z = 2; z <= w - 3; z += 2)
            {
                for (final int x : new int[] {m - 2, m + 2})
                {
                    for (int y = g + 1; y <= g + 3; y++)
                    {
                        c.set(x, y, z, s(Blocks.STRIPPED_DARK_OAK_LOG));
                    }
                }
                for (int x = m - 2; x <= m + 2; x++)
                {
                    c.set(x, g + 4, z, s(Blocks.STRIPPED_DARK_OAK_LOG).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
                }
            }
            for (int z = 2; z <= w - 3; z++)
            {
                for (int x = m - 2; x <= m + 2; x++)
                {
                    if (Brush.noise(seed, x, g + 5, z) < 0.8)
                    {
                        c.set(x, g + 5, z, leaves);
                    }
                    if (z % 2 == 1 && Brush.noise(seed + 1, x, g, z) < 0.35 && Math.abs(x - m) <= 1)
                    {
                        c.set(x, g + 4, z, s(Blocks.WEEPING_VINES));
                    }
                }
            }
            for (int z = 4; z <= w - 5; z += 4)
            {
                c.set(m, g + 3, z, s(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
                c.set(m, g + 4, z, s(Blocks.CHAIN));
                // The lantern hangs from the leaves above the chain
                c.set(m, g + 5, z, leaves);
            }
            // Benches in the bays, flower beds along both sides
            for (int z = 3; z <= w - 4; z += 4)
            {
                c.set(m - 2, g + 1, z, Mats.BANC.facing(Direction.EAST));
                c.set(m + 2, g + 1, z, Mats.BANC.facing(Direction.WEST));
            }
            for (int z = 1; z < w - 1; z++)
            {
                for (final int x : new int[] {m - 4, m - 3, m + 3, m + 4})
                {
                    if (x > 0 && x < w - 1)
                    {
                        c.set(x, g + 1, z, Math.abs(x - m) == 4 ? Mats.HAIE.get() : Brush.flower(seed, x, g + 1, z));
                    }
                }
            }
        }
    }

    /**
     * The great oak: ring of paving and benches round its foot, flower beds beyond, lanterns hanging from its crown,
     * a cat or two sleeping at its roots.
     */
    public static final class GrandArbre extends Coin
    {
        public static final String ID = "grand_arbre_lanternes";

        @Override
        protected void draw(final Site site, final Canvas c, final int g, final int m, final long seed)
        {
            final int w = site.width();
            for (int x = 0; x < w; x++)
            {
                for (int z = 0; z < w; z++)
                {
                    final double r = dist(x, z, m);
                    if (r <= 5.6)
                    {
                        c.set(x, g, z, r >= 4.7 ? Palettes.PIERRE_USEE.get() : Brush.noise(seed, x, g, z) < 0.5 ? Mats.PAVE_PLACE.get() : Mats.PAVE_B.get());
                    }
                    else if (r <= 7.6 && r > 6.2)
                    {
                        c.set(x, g + 1, z, r > 7.0 ? Mats.HAIE.get() : Brush.flower(seed, x, g + 1, z));
                    }
                    else
                    {
                        flower(c, x, g, z, seed, 7);
                    }
                }
            }
            // The plot's east edge runs along the great stair: the crown leans west, off the stair's gate
            Trees.lanternTree(c, m, g, m, seed, -2);
            for (final int sx : new int[] {-1, 1})
            {
                for (final int sz : new int[] {-1, 1})
                {
                    final int bx = m + 3 * sx;
                    final int bz = m + 3 * sz;
                    c.set(bx, g + 1, bz, Mats.BANC.facing(toward(bx, bz, m)));
                }
            }
            // Offerings at the roots: crates, a barrel, a pot of flowers
            c.set(m - 2, g + 1, m + 3, Mats.CAISSE_POMMES.get());
            c.set(m + 2, g + 1, m - 3, s(Blocks.BARREL));
            c.set(m + 3, g + 1, m, Brush.pottedFlower(seed, m + 3, g + 1, m));
            site.animal(m + 3, g + 1, m + 2, "minecraft:cat", "chat-0");
            site.animal(m - 3, g + 1, m - 1, "minecraft:cat", "chat-1");
        }
    }
}
