package fr.kodistan.interregne.cite.palais;

import fr.kodistan.interregne.cite.build.Brush;
import fr.kodistan.interregne.economy.VaultHoardBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Imperial Treasury (n° 4), 20 × 20 in the west wing: a mound of gold in tiers under a ring of lanterns. The mound is
 * drawn in four tiers, from the outer apron to the crown, and only as many of them stand as the Empire's treasury deserves
 * (see {@link #tiersFor} and {@link ImperialHoard}): each tier is a rectangle of the plan below, kept apart from the furniture.
 * <pre>
 *   tier 1  x 5…18, z 28…41   coin piles, stage 2          from 1 Couronne
 *   tier 2  x 7…16, z 30…39   gold bars on gold blocks      from 1 000
 *   tier 3  x 9…14, z 32…37   gold blocks two high, coins   from 10 000
 *   tier 4  x 10…13, z 33…36  gold blocks three high, chests overflowing and gems, from 100 000
 * </pre>
 * What a column of the mound holds is decided by one function, {@link #stateAt}, used both when the palace is drawn (every
 * tier, so the offline pictures show the full hoard) and when the treasury moves (only the tiers earned).
 */
final class Tresor
{
    static final int[][] TIERS = {{5, 28, 18, 41}, {7, 30, 16, 39}, {9, 32, 14, 37}, {10, 33, 13, 36}};

    /** The treasury, in Couronnes, from which each tier shows: a coin, a sac, a coffret, the Trésor du dragon. */
    static final long[] THRESHOLDS = {1, 1_000, 10_000, 100_000};

    /** Height of the mound above its floor row, in blocks (the crown is the fourth). */
    static final int HEIGHT = 4;

    /** Where the "pnj" layer sets the hoard's anchor block, in the palace's frame (a corner of tier 1, on the floor row). */
    static final int ANCHOR_X = 5;
    static final int ANCHOR_Z = 28;

    /** Fixed, so that the mound drawn with the palace and the one the treasury rebuilds look the same. */
    private static final long SEED = 0x7E50A1L;

    private Tresor()
    {
    }

    /**
     * How many tiers a treasury of this size earns, 0 to 4.
     */
    static int tiersFor(final long balance)
    {
        int tiers = 0;
        while (tiers < THRESHOLDS.length && balance >= THRESHOLDS[tiers])
        {
            tiers++;
        }
        return tiers;
    }

    private static BlockState hoard(final VaultHoardBlock.Kind kind, final int stage, final int x, final int z)
    {
        BlockState s = Pen.HOARD.get();
        if (s.hasProperty(VaultHoardBlock.KIND))
        {
            s = s.setValue(VaultHoardBlock.KIND, kind).setValue(VaultHoardBlock.STAGE, stage).setValue(VaultHoardBlock.FACING,
              Direction.from2DDataValue((int) (Brush.noise(SEED, x, 3, z) * 4)));
        }
        return s;
    }

    private static boolean inside(final int tier, final int x, final int z)
    {
        final int[] t = TIERS[tier - 1];
        return x >= t[0] && x <= t[2] && z >= t[1] && z <= t[3];
    }

    /**
     * What the column (x, z) of the mound holds at {@code dy} blocks above the floor row, when {@code tiers} tiers stand: the
     * highest tier standing over the column decides, and air is above it.
     */
    static BlockState stateAt(final int tiers, final int x, final int z, final int dy)
    {
        int tier = Math.min(tiers, TIERS.length);
        while (tier > 0 && !inside(tier, x, z))
        {
            tier--;
        }
        final BlockState air = Blocks.AIR.defaultBlockState();
        return switch (tier)
        {
            case 1 ->
            {
                final int[] t = TIERS[0];
                final boolean edge = x == t[0] || x == t[2] || z == t[1] || z == t[3];
                yield dy == 0 ? hoard(VaultHoardBlock.Kind.PILE, edge ? 1 : 2 + (Brush.noise(SEED, x, 0, z) < 0.3 ? 1 : 0), x, z) : air;
            }
            case 2 -> dy == 0 ? Pen.GOLD.get()
                        : dy == 1 ? hoard(VaultHoardBlock.Kind.INGOTS, 3 + (int) (Brush.noise(SEED, x, 1, z) * 2), x, z) : air;
            case 3 -> dy <= 1 ? Pen.GOLD.get() : dy == 2 ? hoard(VaultHoardBlock.Kind.PILE, 5 + (Brush.noise(SEED, x, 2, z) < 0.5 ? 1 : 0), x, z) : air;
            case 4 ->
            {
                final int[] t = TIERS[3];
                final boolean corner = (x == t[0] || x == t[2]) && (z == t[1] || z == t[3]);
                yield dy <= 2 ? Pen.GOLD.get() : corner ? Pen.GEMME.get() : hoard(VaultHoardBlock.Kind.CHEST, 6, x, z);
            }
            default -> air;
        };
    }

    static void build(final PalaisBuild b)
    {
        final int a = b.fl + 1;
        // A runner from the iron door to the mound, and dark pillars at the corners
        Meubles.carpets(b, 4, 29, 21, 30, a, Blocks.YELLOW_CARPET);
        Meubles.carpets(b, 4, 31, 4, 31, a, Blocks.RED_CARPET);
        for (final int[] c : new int[][] {{2, 25}, {21, 25}, {2, 44}, {21, 44}})
        {
            b.p.box(c[0], a, c[1], c[0], b.f1 - 1, c[1], Pen.PILLAR);
        }
        // The mound, in every tier: the treasury trims it once the city is alive
        for (int x = TIERS[0][0]; x <= TIERS[0][2]; x++)
        {
            for (int z = TIERS[0][1]; z <= TIERS[0][3]; z++)
            {
                for (int dy = 0; dy < HEIGHT; dy++)
                {
                    final BlockState s = stateAt(TIERS.length, x, z, dy);
                    if (!s.isAir())
                    {
                        b.c.set(x, a + dy, z, s);
                    }
                }
            }
        }
        // The hoard's anchor: the treasury looks for it to know where the mound stands and which way the palace turns
        b.site.counter(ANCHOR_X, a, ANCHOR_Z, Direction.SOUTH, "interregne:tresor_de_la_banque");
        // Along the long walls: alcoves of gems and jewels under lanterns, iron bars before them
        for (int x = 5; x <= 18; x += 3)
        {
            for (final int z : new int[] {26, 43})
            {
                b.c.set(x, a, z, Pen.QUARTZ.get());
                b.c.set(x, a + 1, z, hoard(x % 2 == 0 ? VaultHoardBlock.Kind.GEMS : VaultHoardBlock.Kind.JEWELS, 3 + (x % 3), x, z));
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
        // One big banner where the pair of red ones hung (two big ones two apart would overlap), else the pair
        if (!b.p.grandeBanniere(21, a + 4, 29, Direction.WEST))
        {
            Meubles.banner(b, 21, a + 4, 30, Direction.WEST);
            Meubles.banner(b, 21, a + 4, 28, Direction.WEST);
        }
        // Two guards, in iron, either side of the door
        b.c.set(20, a, 28, Pen.MANNEQUIN.facing(Direction.NORTH));
        b.c.set(20, a, 31, Pen.MANNEQUIN.facing(Direction.NORTH));
    }
}
