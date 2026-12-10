package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The small things the stair and the gardens share: trees, hedges, tall flowers, round garden pavilions, basins, pergolas.
 * Everything stands on a ground block at {@code y}.
 */
final class Decor
{
    enum Tree
    {
        CERISIER, POMMIER, AZALEE, ORANGER
    }

    private Decor()
    {
    }

    static BlockState leaves(final Block b)
    {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    /** A flowering garden tree: a trunk three to four blocks high, a rounded crown, its leaves never rotting. */
    static void tree(final Pen p, final long seed, final int x, final int y, final int z, final Tree kind)
    {
        final Block log = switch (kind)
        {
            case CERISIER -> Blocks.CHERRY_LOG;
            default -> Blocks.OAK_LOG;
        };
        final int h = 3 + (int) (Brush.noise(seed, x, 7, z) * 2);
        p.box(x, y + 1, z, x, y + h, z, log.defaultBlockState());
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                for (int dy = -1; dy <= 2; dy++)
                {
                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) * 1.3 > 3.6 || (dx == 0 && dz == 0 && dy < 0))
                    {
                        continue;
                    }
                    final double n = Brush.noise(seed, x + dx, y + dy, z + dz);
                    final Block leaf = switch (kind)
                    {
                        case CERISIER -> Blocks.CHERRY_LEAVES;
                        case POMMIER -> n < 0.12 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES;
                        case AZALEE -> n < 0.6 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES;
                        case ORANGER -> n < 0.3 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES;
                    };
                    p.setIfAir(x + dx, y + h + dy, z + dz, leaves(leaf));
                }
            }
        }
    }

    /** A planter of stone round a tree. */
    static void planted(final Pen p, final long seed, final int cx, final int y, final int cz, final Tree kind)
    {
        for (int x = cx - 1; x <= cx + 1; x++)
        {
            for (int z = cz - 1; z <= cz + 1; z++)
            {
                final boolean mid = x == cx && z == cz;
                p.set(x, y, z, Pen.STONE);
                p.set(x, y + 1, z, mid ? Blocks.GRASS_BLOCK.defaultBlockState() : Pen.QUARTZ_B.slab(false));
            }
        }
        tree(p, seed, cx, y + 1, cz, kind);
    }

    /** A two-block plant (rose bush, peony, lilac) on the ground block at y. */
    static void tall(final Pen p, final int x, final int y, final int z, final Block plant)
    {
        final BlockState low = plant.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        p.set(x, y + 1, z, low);
        p.set(x, y + 2, z, low.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    static void hedge(final Pen p, final int x, final int y, final int z, final int height)
    {
        for (int i = 1; i <= height; i++)
        {
            p.set(x, y + i, z, Palettes.HAIE.get());
        }
    }

    /** A cone of clipped leaves on a trunk: topiary. */
    static void topiary(final Pen p, final int x, final int y, final int z)
    {
        p.set(x, y + 1, z, Blocks.OAK_LOG.defaultBlockState());
        final int[] radii = {2, 1, 1, 0};
        for (int i = 0; i < radii.length; i++)
        {
            for (int dx = -radii[i]; dx <= radii[i]; dx++)
            {
                for (int dz = -radii[i]; dz <= radii[i]; dz++)
                {
                    if (radii[i] < 2 || Math.abs(dx) + Math.abs(dz) < 4)
                    {
                        p.setIfAir(x + dx, y + 2 + i, z + dz, Palettes.HAIE.get());
                    }
                }
            }
        }
    }

    /**
     * A round garden pavilion, radius 4, on a floor at y: eight pillars, a plank ceiling with a stone ring, a red cone, a
     * bench on two sides of a flowering pedestal.
     */
    static void gazebo(final Pen p, final long seed, final int cx, final int cz, final int y)
    {
        final int r = 4;
        for (int x = cx - r; x <= cx + r; x++)
        {
            for (int z = cz - r; z <= cz + r; z++)
            {
                if (Pen.disc(cx, cz, r - 0.4, x, z))
                {
                    p.set(x, y, z, ((x + z) & 1) == 0 ? Pen.QUARTZ.get() : Pen.TRIM.get());
                }
            }
        }
        for (final int[] k : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}})
        {
            final int px = cx + k[0];
            final int pz = cz + k[1];
            p.set(px, y + 1, pz, Pen.QUARTZ.get());
            p.box(px, y + 2, pz, px, y + 5, pz, Pen.PILLAR);
            p.set(px, y + 6, pz, Pen.QUARTZ.get());
        }
        for (int x = cx - r; x <= cx + r; x++)
        {
            for (int z = cz - r; z <= cz + r; z++)
            {
                if (Pen.disc(cx, cz, 3.4, x, z))
                {
                    p.set(x, y + 6, z, Pen.outline(cx, cz, 3.4, x, z) ? Pen.TRIM.get() : Pen.PLANKS.get());
                }
            }
        }
        final int apex = Pen.cone(p.c, cx, cz, 3.4, y + 7, 1.7, Palettes.TUILE_ROUGE);
        p.set(cx, apex, cz, Pen.GOLD.get());
        p.set(cx, apex + 1, cz, Pen.GIROUETTE.get());
        p.set(cx, y + 1, cz, Pen.QUARTZ.get());
        p.set(cx, y + 2, cz, Brush.pottedFlower(seed, cx, y, cz));
        p.chandelier(cx, y + 6, cz, 0);
        p.set(cx + 1, y + 1, cz, Pen.BANC.facing(Direction.EAST));
        p.set(cx - 1, y + 1, cz, Pen.BANC.facing(Direction.WEST));
    }

    /** A round basin of radius r with a quartz rim, water inside and a jet pillar crowned by a gem. */
    static void basin(final Pen p, final int cx, final int cz, final int y, final int r, final boolean jet)
    {
        for (int x = cx - r; x <= cx + r; x++)
        {
            for (int z = cz - r; z <= cz + r; z++)
            {
                if (Pen.outline(cx, cz, r, x, z))
                {
                    p.set(x, y, z, Pen.QUARTZ.get());
                    p.set(x, y + 1, z, Pen.QUARTZ_B.slab(false));
                }
                else if (Pen.disc(cx, cz, r, x, z))
                {
                    p.set(x, y, z, Blocks.WATER.defaultBlockState());
                    p.set(x, y - 1, z, Pen.STONE.get());
                    p.set(x, y + 1, z, Pen.AIR);
                    p.set(x, y + 2, z, Pen.AIR);
                }
            }
        }
        if (jet)
        {
            p.set(cx, y, cz, Pen.QUARTZ.get());
            p.box(cx, y + 1, cz, cx, y + 3, cz, Pen.PILLAR);
            p.set(cx, y + 4, cz, Pen.GEMME.get());
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                p.set(cx + d.getStepX(), y + 1, cz + d.getStepZ(), Pen.BEC.facing(d));
            }
        }
    }

    /** A pergola over a straight walk: posts every three blocks, beams on top, vines hanging between. */
    static void pergola(final Pen p, final int x0, final int z0, final int x1, final int z1, final int y)
    {
        final int dx = Integer.signum(x1 - x0);
        final int dz = Integer.signum(z1 - z0);
        final int n = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        // The walk's width runs across the direction of travel
        final int ax = dx == 0 ? 1 : 0;
        final int az = dz == 0 ? 1 : 0;
        for (int i = 0; i <= n; i++)
        {
            final int x = x0 + dx * i;
            final int z = z0 + dz * i;
            for (final int s : new int[] {-2, 2})
            {
                final int px = x + ax * s;
                final int pz = z + az * s;
                if (i % 3 == 0)
                {
                    p.box(px, y + 1, pz, px, y + 4, pz, Pen.PILLAR);
                    p.set(px, y + 5, pz, Pen.QUARTZ.get());
                }
                else
                {
                    p.set(px, y + 5, pz, Pen.QUARTZ_B.slab(true));
                }
            }
            for (int s = -1; s <= 1; s++)
            {
                final int px = x + ax * s;
                final int pz = z + az * s;
                if (i % 3 == 0)
                {
                    p.set(px, y + 5, pz, Pen.PLANKS_B.slab(false));
                }
                else if (s != 0 && i % 2 == 0)
                {
                    p.set(px, y + 5, pz, Palettes.HAIE.get());
                    p.set(px, y + 4, pz, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                }
            }
        }
    }

    /** A bench with its back to {@code back}. */
    static void bench(final Pen p, final int x, final int y, final int z, final Direction faces)
    {
        p.set(x, y + 1, z, Pen.BANC.facing(faces));
    }
}
