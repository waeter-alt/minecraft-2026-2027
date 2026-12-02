package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.build.Palettes;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The portal hall, under the nave: a long vaulted room reached by a wide stair from the porch, with ten gates set into
 * its two long walls (seven arenas in red and gold, three dungeons in violet and black), a dais at the far end where the
 * portal keeper stands before a giant gem, and floating books. Each gate is a stone frame around a
 * {@link PortalBlock} surface that carries its portal's number.
 *
 * <p>The hall is x 8…18 between the frames' planes (x 7 and x 19), z 6…38, floor at h {@value #FLOOR}, its ceiling the
 * nave's floor. West wall: arenas 1 to 5, from the back; east wall: arenas 6 and 7, then dungeons 1 to 3.
 */
final class SalleDesPortails
{
    static final int FLOOR = -9;
    static final int[] JAMBS = {8, 12, 16, 20, 24, 28};

    private final Ctx k;

    SalleDesPortails(final Ctx k)
    {
        this.k = k;
    }

    void build()
    {
        shell();
        gates();
        dais();
        stairs();
        decor();
    }

    private void shell()
    {
        // Stone around, then the hall's air
        k.box(5, FLOOR, 5, 21, -1, 39, Blocks.STONE_BRICKS.defaultBlockState());
        for (int x = 5; x <= 21; x++)
        {
            for (int h = FLOOR; h <= -1; h++)
            {
                for (final int z : new int[] {5, 39})
                {
                    k.set(x, h, z, k.stone(x, h, z));
                }
            }
        }
        k.air(7, FLOOR + 1, 6, 19, -1, 38);
        for (int x = 7; x <= 19; x++)
        {
            for (int z = 6; z <= 38; z++)
            {
                k.set(x, FLOOR, z, ((x + z) & 1) == 0 ? Palettes.PIERRE_CHAINE.get() : Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            }
        }
        // A red runner down the middle, edged with gold
        for (int z = 9; z <= 31; z++)
        {
            k.set(13, FLOOR + 1, z, Blocks.RED_CARPET.defaultBlockState());
            k.set(12, FLOOR + 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
            k.set(14, FLOOR + 1, z, Blocks.YELLOW_CARPET.defaultBlockState());
        }
        // Ribs across the ceiling at each frame, and stone brackets along the walls
        for (final int z : JAMBS)
        {
            for (int x = 8; x <= 18; x++)
            {
                k.set(x, -1, z, x == 13 ? EgliseMats.RUNIQUE.get() : Palettes.PIERRE_CHAINE.get());
            }
        }
        for (int z = 6; z <= 38; z++)
        {
            k.set(8, -1, z, Ctx.STONE_STAIRS.stairs(Direction.WEST, true));
            k.set(18, -1, z, Ctx.STONE_STAIRS.stairs(Direction.EAST, true));
        }
    }

    private void gates()
    {
        int arena = 0;
        for (int side = 0; side < 2; side++)
        {
            for (int n = 0; n < 5; n++)
            {
                final int index = side == 0 ? n : n < 2 ? PortalDefs.ARENAS - 2 + n : PortalDefs.ARENAS + (n - 2);
                gate(side == 0, JAMBS[n], index);
                arena++;
            }
        }
        if (arena != PortalDefs.COUNT)
        {
            throw new IllegalStateException("dix portails attendus");
        }
    }

    /**
     * One gate: jambs, a lintel with its keystone, the surface in the wall behind, a lantern at each side.
     */
    private void gate(final boolean west, final int jamb, final int index)
    {
        final boolean dungeon = PortalDefs.byIndex(index).dungeon();
        final int frame = west ? 7 : 19;
        final int surface = west ? 6 : 20;
        final Direction toHall = west ? Direction.EAST : Direction.WEST;
        final Mat post = dungeon ? Mat.of(Blocks.POLISHED_BLACKSTONE_BRICKS) : Palettes.PIERRE_CHAINE;
        final Mat lintel = dungeon ? Mat.of(Blocks.CRYING_OBSIDIAN) : EgliseMats.RUNIQUE;
        for (int h = FLOOR + 1; h <= FLOOR + 6; h++)
        {
            for (final int z : new int[] {jamb, jamb + 4})
            {
                k.set(frame, h, z, h == FLOOR + 3 ? EgliseMats.RUNIQUE.get() : h % 2 == 0 ? post.get() : Ctx.CHISELED.get());
            }
        }
        for (int z = jamb; z <= jamb + 4; z++)
        {
            k.set(frame, FLOOR + 6, z, lintel.get());
            k.set(frame, FLOOR + 7, z, k.stone(frame, FLOOR + 7, z));
        }
        k.set(frame, FLOOR + 6, jamb + 2, dungeon ? EgliseMats.RUNIQUE.get() : Blocks.GOLD_BLOCK.defaultBlockState());
        // Behind the opening: the surface of the portal and, above, the wall
        for (int z = jamb + 1; z <= jamb + 3; z++)
        {
            for (int h = FLOOR + 1; h <= FLOOR + 5; h++)
            {
                k.set(frame, h, z, Blocks.AIR.defaultBlockState());
                k.set(surface, h, z, EgliseMats.portal(index, Direction.Axis.Z));
            }
            k.set(surface, FLOOR + 6, z, EgliseMats.RUNIQUE.get());
            k.set(frame, FLOOR, z, Palettes.PIERRE_CHAINE.get());
        }
        // Lanterns on little posts in front of both jambs; a banner above the gate, its colour tells what it leads to
        final int hallSide = west ? frame + 1 : frame - 1;
        for (final int z : new int[] {jamb, jamb + 4})
        {
            if (!(z == jamb && jamb > JAMBS[0] && false))
            {
                k.set(hallSide, FLOOR + 1, z, Ctx.STONE_WALL.get());
                k.set(hallSide, FLOOR + 2, z, dungeon ? Blocks.SOUL_LANTERN.defaultBlockState() : Palettes.LANTERNE.get());
            }
        }
        final Mat banner = dungeon ? Mat.kit("banniere_imperiale", Blocks.PURPLE_WALL_BANNER) : Mat.kit("banniere_imperiale", Blocks.RED_WALL_BANNER);
        k.set(hallSide, FLOOR + 8, jamb + 2, banner.facing(toHall));
        if (k.c.isAir(hallSide, k.y(FLOOR + 8), jamb + 2 + 0))
        {
            k.set(frame + (west ? 0 : 0), FLOOR + 8, jamb + 2, k.stone(frame, FLOOR + 8, jamb + 2));
        }
    }

    private void dais()
    {
        // The dais at the far end: three steps, the keeper's platform, a giant gem and two floating books
        for (int x = 9; x <= 17; x++)
        {
            for (int z = 6; z <= 9; z++)
            {
                final int h = z <= 7 ? FLOOR + 2 : FLOOR + 1;
                for (int y = FLOOR + 1; y <= h; y++)
                {
                    k.set(x, y, z, x >= 11 && x <= 15 || z <= 7 ? k.stone(x, y, z) : Blocks.AIR.defaultBlockState());
                }
            }
        }
        for (int x = 11; x <= 15; x++)
        {
            k.set(x, FLOOR + 1, 8, Palettes.PIERRE_CHAINE.get());
            k.set(x, FLOOR + 2, 8, Palettes.PIERRE_CHAINE.get());
            k.set(x, FLOOR + 1, 9, Ctx.STONE_STAIRS.stairs(Direction.NORTH, false));
            k.set(x, FLOOR + 3, 7, Blocks.AIR.defaultBlockState());
        }
        for (int x = 11; x <= 15; x++)
        {
            k.set(x, FLOOR + 2, 8, Palettes.PIERRE_CHAINE.get());
        }
        k.set(13, FLOOR + 3, 6, EgliseMats.RUNIQUE.get());
        k.set(13, FLOOR + 4, 6, Mat.kit("gemme_geante", Blocks.AMETHYST_CLUSTER).get());
        for (final int x : new int[] {10, 16})
        {
            k.set(x, FLOOR + 3, 7, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, Direction.SOUTH));
            k.set(x, FLOOR + 4, 7, Mat.kit("livre_flottant", Blocks.ENCHANTING_TABLE).get());
        }
        for (final int x : new int[] {11, 15})
        {
            k.set(x, FLOOR + 3, 8, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
        }
        // The portal keeper, facing the stair
        k.site.vendor(13, k.y(FLOOR + 3), 8, Direction.SOUTH, PortalService.KEEPER);
    }

    private void stairs()
    {
        // The grand stair, two wide, from the porch's floor to the hall; the west end of the hall is its landing
        for (final int x : new int[] {8, 9})
        {
            Brush.flight(k.c, x, 29, k.y(FLOOR), k.y(0), Direction.SOUTH, Ctx.STONE_STAIRS);
            k.set(x, FLOOR + 1, 28, Blocks.AIR.defaultBlockState());
        }
        // Rails along the stair
        for (int z = 31; z <= 38; z++)
        {
            k.set(10, FLOOR + 1 + (z - 29), z, Blocks.AIR.defaultBlockState());
        }
    }

    private void decor()
    {
        // A runic ring in the floor in front of the dais, and lanterns hanging from the ceiling ribs
        for (int dx = -3; dx <= 3; dx++)
        {
            for (int dz = -3; dz <= 3; dz++)
            {
                final double d = Math.hypot(dx, dz);
                if (d >= 2.6 && d <= 3.4)
                {
                    k.set(13 + dx, FLOOR, 14 + 8 + dz, EgliseMats.RUNIQUE.get());
                }
            }
        }
        for (final int z : new int[] {10, 14, 18, 22, 26})
        {
            for (final int x : new int[] {11, 15})
            {
                k.chandelier(x, 0, z, 2);
            }
        }
        k.chandelier(13, 0, 30, 2);
        // Barrels and crates of arriving fighters' gear near the stair
        k.set(18, FLOOR + 1, 36, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        k.set(18, FLOOR + 1, 35, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        k.set(18, FLOOR + 2, 36, Palettes.LANTERNE.get());
        final BlockState rack = Blocks.CHISELED_BOOKSHELF.defaultBlockState();
        for (int z = 31; z <= 33; z++)
        {
            k.set(18, FLOOR + 1, z, rack);
        }
    }
}
