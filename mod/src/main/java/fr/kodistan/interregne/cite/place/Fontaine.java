package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Canvas;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Palettes;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Mats;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The fountain of the square, at the plan's origin: a wide basin with a scalloped rim, a bowl on a stem, a smaller bowl
 * above it, and the kit's giant gem as a crown, twelve blocks high in all. Water stays in its bowls (no jets that would
 * flow over the paving): the life comes from the four wall spouts under the middle bowl, the lights glowing under the
 * water, the lamps, the benches and the flower beds around. Drawn in plan coordinates on the block (0, 0).
 */
public final class Fontaine implements CiteStructure
{
    public static final String ID = "fontaine_etages";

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
        final Canvas c = site.canvas();
        final int g = site.ground(0, 0);
        final long seed = site.seed();
        final BlockState stone = Palettes.PIERRE.get();
        final BlockState water = Blocks.WATER.defaultBlockState();
        final BlockState air = Blocks.AIR.defaultBlockState();
        for (int dx = -14; dx <= 14; dx++)
        {
            for (int dz = -14; dz <= 14; dz++)
            {
                final double r = Math.hypot(dx, dz);
                if (r <= 9.4)
                {
                    c.set(dx, g, dz, Brush.noise(seed, dx, g, dz) < 0.25 ? Palettes.PIERRE_USEE.get() : stone);
                }
                if (r <= 8.2)
                {
                    c.set(dx, g + 1, dz, water);
                }
                else if (r <= 9.4)
                {
                    // The rim: a course of stone, a low slab on every other stone as scallops
                    c.set(dx, g + 1, dz, Brush.noise(seed, dx, g + 1, dz) < 0.2 ? Palettes.PIERRE_USEE.get() : stone);
                    final double a = Math.atan2(dz, dx) / (Math.PI / 16);
                    if (Math.floorMod((int) Math.floor(a), 2) == 0)
                    {
                        c.set(dx, g + 2, dz, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                    }
                }
                // Lights under the water
                if (r > 5.5 && r < 6.5 && Math.abs(Math.atan2(dz, dx) / (Math.PI / 4) - Math.rint(Math.atan2(dz, dx) / (Math.PI / 4))) < 0.12)
                {
                    c.set(dx, g, dz, Blocks.SEA_LANTERN.defaultBlockState());
                }
            }
        }

        // Stem and the middle bowl
        for (int dx = -2; dx <= 2; dx++)
        {
            for (int dz = -2; dz <= 2; dz++)
            {
                final double r = Math.hypot(dx, dz);
                if (r <= 1.6)
                {
                    for (int y = g + 1; y <= g + 2; y++)
                    {
                        c.set(dx, y, dz, y == g + 2 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : stone);
                    }
                }
            }
        }
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            // The spouts pour into the basin under them: no bowl of their own
            Mats.bec(c, 2 * d.getStepX(), g + 2, 2 * d.getStepZ(), d);
        }
        for (int dx = -5; dx <= 5; dx++)
        {
            for (int dz = -5; dz <= 5; dz++)
            {
                final double r = Math.hypot(dx, dz);
                if (r <= 4.7)
                {
                    c.set(dx, g + 3, dz, stone);
                    if (r > 3.6)
                    {
                        // An upside-down corbel under the bowl's lip, held by the bowl above
                        final Direction out = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                        c.set(dx, g + 2, dz, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, out.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
                    }
                    if (r <= 3.7)
                    {
                        c.set(dx, g + 4, dz, r <= 1.6 ? stone : water);
                    }
                    else
                    {
                        c.set(dx, g + 4, dz, stone);
                        final double a = Math.atan2(dz, dx) / (Math.PI / 12);
                        if (Math.floorMod((int) Math.floor(a), 2) == 0)
                        {
                            c.set(dx, g + 5, dz, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                        }
                    }
                }
            }
        }

        // Upper stem and the small bowl
        for (int y = g + 4; y <= g + 7; y++)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    if (Math.hypot(dx, dz) <= 1.2)
                    {
                        c.set(dx, y, dz, y % 2 == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : stone);
                    }
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                final double r = Math.hypot(dx, dz);
                if (r <= 3.0)
                {
                    c.set(dx, g + 8, dz, stone);
                    if (r <= 2.2)
                    {
                        c.set(dx, g + 9, dz, r <= 1.2 ? stone : water);
                    }
                    else
                    {
                        c.set(dx, g + 9, dz, stone);
                        final double a = Math.atan2(dz, dx) / (Math.PI / 8);
                        if (Math.floorMod((int) Math.floor(a), 2) == 0)
                        {
                            c.set(dx, g + 10, dz, Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                        }
                    }
                }
            }
        }
        for (int y = g + 9; y <= g + 11; y++)
        {
            c.set(0, y, 0, y == g + 10 ? Palettes.PIERRE_CHAINE.get() : Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        }
        c.set(0, g + 12, 0, Mats.GEMME.get());

        surroundings(c, g, seed, air);
    }

    /**
     * Lamps on the diagonals, a bench each side of every lamp facing the fountain, a flower bed behind each.
     */
    private static void surroundings(final Canvas c, final int g, final long seed, final BlockState air)
    {
        for (final int sx : new int[] {-1, 1})
        {
            for (final int sz : new int[] {-1, 1})
            {
                Lampadaires.lamp(c, 8 * sx, g, 8 * sz);
            }
        }
        for (int k = 0; k < 8; k++)
        {
            final double a = Math.toRadians(22.5 + 45 * k);
            final int bx = (int) Math.round(Math.cos(a) * 11.3);
            final int bz = (int) Math.round(Math.sin(a) * 11.3);
            final Direction toward = Math.abs(bx) >= Math.abs(bz) ? (bx > 0 ? Direction.WEST : Direction.EAST) : (bz > 0 ? Direction.NORTH : Direction.SOUTH);
            c.set(bx, g + 1, bz, Mats.BANC.facing(toward));
        }
        for (int dx = -15; dx <= 15; dx++)
        {
            for (int dz = -15; dz <= 15; dz++)
            {
                final double r = Math.hypot(dx, dz);
                if (r < 12.4 || r > 14.0)
                {
                    continue;
                }
                final double a = Math.atan2(dz, dx) / (Math.PI / 2) - 0.5;
                if (Math.abs(a - Math.rint(a)) * 90 > 17)
                {
                    continue;
                }
                c.set(dx, g, dz, Blocks.GRASS_BLOCK.defaultBlockState());
                if (r > 13.2)
                {
                    c.set(dx, g + 1, dz, Mats.HAIE.get());
                }
                else
                {
                    c.set(dx, g + 1, dz, Brush.flower(seed, dx, g + 1, dz));
                }
            }
        }
    }
}
