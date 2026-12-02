package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Imperial Treasury (n° 4), 20 × 20 in the west wing: a mound of gold in tiers under a ring of lanterns. The mound is
 * drawn in four tiers, from the outer apron to the crown, so that a later piece of logic can show only as many of them as the
 * Treasury's balance deserves: each tier is a rectangle of the plan below, kept apart from the furniture.
 * <pre>
 *   tier 1  x 5…18, z 28…41   coin piles, stage 2
 *   tier 2  x 7…16, z 30…39   gold bars on a bed of gold blocks, stage 4
 *   tier 3  x 9…14, z 32…37   gold blocks two high, a heap of coins on top
 *   tier 4  x 10…13, z 33…36  gold blocks three high, chests overflowing and gems
 * </pre>
 */
final class Tresor
{
    static final int[][] TIERS = {{5, 28, 18, 41}, {7, 30, 16, 39}, {9, 32, 14, 37}, {10, 33, 13, 36}};

    private Tresor()
    {
    }

    private static BlockState hoard(final PalaisBuild b, final VaultHoardBlock.Kind kind, final int stage, final int x, final int z)
    {
        BlockState s = Pen.HOARD.get();
        if (s.hasProperty(VaultHoardBlock.KIND))
        {
            s = s.setValue(VaultHoardBlock.KIND, kind).setValue(VaultHoardBlock.STAGE, stage).setValue(VaultHoardBlock.FACING,
              Direction.from2DDataValue((int) (Brush.noise(b.seed, x, 3, z) * 4)));
        }
        return s;
    }

    static void build(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        final long seed = b.seed;
        // A runner from the iron door to the mound, and dark pillars at the corners
        Meubles.carpets(b, 4, 29, 21, 30, a, Blocks.YELLOW_CARPET);
        Meubles.carpets(b, 4, 31, 4, 31, a, Blocks.RED_CARPET);
        for (final int[] c : new int[][] {{2, 25}, {21, 25}, {2, 44}, {21, 44}})
        {
            b.p.box(c[0], a, c[1], c[0], b.f1 - 1, c[1], Pen.PILLAR);
        }
        // Tier 1: coin piles, 14 × 14
        for (int x = TIERS[0][0]; x <= TIERS[0][2]; x++)
        {
            for (int z = TIERS[0][1]; z <= TIERS[0][3]; z++)
            {
                final boolean edge = x == TIERS[0][0] || x == TIERS[0][2] || z == TIERS[0][1] || z == TIERS[0][3];
                b.c.set(x, a, z, hoard(b, VaultHoardBlock.Kind.PILE, edge ? 1 : 2 + (Brush.noise(seed, x, 0, z) < 0.3 ? 1 : 0), x, z));
            }
        }
        // Tier 2: gold bars, on a layer of gold
        for (int x = TIERS[1][0]; x <= TIERS[1][2]; x++)
        {
            for (int z = TIERS[1][1]; z <= TIERS[1][3]; z++)
            {
                b.c.set(x, a, z, Pen.GOLD.get());
                b.c.set(x, a + 1, z, hoard(b, VaultHoardBlock.Kind.INGOTS, 3 + (int) (Brush.noise(seed, x, 1, z) * 2), x, z));
            }
        }
        // Tier 3
        for (int x = TIERS[2][0]; x <= TIERS[2][2]; x++)
        {
            for (int z = TIERS[2][1]; z <= TIERS[2][3]; z++)
            {
                b.p.box(x, a, z, x, a + 1, z, Pen.GOLD);
                b.c.set(x, a + 2, z, hoard(b, VaultHoardBlock.Kind.PILE, 5 + (Brush.noise(seed, x, 2, z) < 0.5 ? 1 : 0), x, z));
            }
        }
        // Tier 4: the crown of the heap
        for (int x = TIERS[3][0]; x <= TIERS[3][2]; x++)
        {
            for (int z = TIERS[3][1]; z <= TIERS[3][3]; z++)
            {
                b.p.box(x, a, z, x, a + 2, z, Pen.GOLD);
                final boolean corner = (x == TIERS[3][0] || x == TIERS[3][2]) && (z == TIERS[3][1] || z == TIERS[3][3]);
                b.c.set(x, a + 3, z, corner ? Pen.GEMME.get() : hoard(b, VaultHoardBlock.Kind.CHEST, 6, x, z));
            }
        }
        // Along the long walls: alcoves of gems and jewels under lanterns, iron bars before them
        for (int x = 5; x <= 18; x += 3)
        {
            for (final int z : new int[] {26, 43})
            {
                b.c.set(x, a, z, Pen.QUARTZ.get());
                b.c.set(x, a + 1, z, hoard(b, x % 2 == 0 ? VaultHoardBlock.Kind.GEMS : VaultHoardBlock.Kind.JEWELS, 3 + (x % 3), x, z));
                b.p.lamp(x, a + 2, z);
                b.c.set(x, a + 3, z, Blocks.IRON_BARS.defaultBlockState());
            }
        }
        // Chandeliers, and the imperial banner over the door
        for (final int x : new int[] {6, 11, 16})
        {
            for (final int z : new int[] {29, 40})
            {
                b.p.chandelier(x, b.f1, z, 3);
            }
        }
        b.p.chandelier(11, b.f1, 34, 2);
        b.p.chandelier(12, b.f1, 35, 2);
        Meubles.banner(b, 21, a + 4, 30, Direction.WEST);
        Meubles.banner(b, 21, a + 4, 28, Direction.WEST);
        // Two guards, in iron, either side of the door
        b.c.set(20, a, 28, Pen.MANNEQUIN.facing(Direction.NORTH));
        b.c.set(20, a, 31, Pen.MANNEQUIN.facing(Direction.NORTH));
    }
}
