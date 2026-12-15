package fr.kodistan.interregne.cite.jeux;

import fr.kodistan.interregne.cite.kit.KitBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The geometry of the archery range, read from its single marker block, the {@code pas_de_tir}, whose {@code facing} is the
 * direction of the shot, and the five targets of the closed hall (cite-retouches-1): two red ones that stand up and fall
 * at 7 blocks, two blue ones that slide at 11 and 12 blocks, a gold one that slides fast and falls now and then at 15.
 * <p>
 * Where a target is and whether it stands is a pure function of the game's clock, the game's seed and the tick it was last
 * hit ({@link #state}): the server, the displays and the tests all read the same answer.
 *
 * @param anchor the pas de tir block: the shooter stands on it, the ground of the lane is at its bottom;
 * @param dir    the direction of the shot.
 */
public record ArcheryRange(BlockPos anchor, Direction dir)
{
    public static final String BLOCK = "pas_de_tir";

    /** Height of the discs' centre above the ground (the three models are drawn so). */
    public static final double CENTRE_HEIGHT = 1.25;
    /** The sliding targets run this far to each side of the lane's axis (the lane is 5 blocks to each side, StandDeTir.LANE_HALF). */
    public static final double RUN = 4.0;
    /** Ticks a target lies down once hit (1.5 s), before it goes back to its own rhythm. */
    public static final int KNOCKED = 30;
    /** Ticks a target takes to fall or to stand up again, on the display only. */
    public static final int FALL = 4;

    /**
     * What a target does, and what a hit on it is worth (its colour tells: red 5, blue 7, gold 10).
     */
    public enum TargetKind
    {
        /** Fixed, stands up 2 to 3 s then lies down 1 to 2 s (the game's seed draws both). */
        BASCULE(5),
        /** Slides from one side of the lane to the other and back. */
        GLISSE(7),
        /** Slides fast and lies down one second in three. */
        GLISSE_BASCULE(10);

        private final int value;

        TargetKind(final int value)
        {
            this.value = value;
        }

        public int value()
        {
            return value;
        }
    }

    /**
     * One target of the lane.
     *
     * @param kind   what it does and what it is worth;
     * @param block  the kit block its display shows (models made in Blockbench);
     * @param depth  distance of its plane from the pas de tir;
     * @param across where a fixed target stands across the lane (0 for a sliding one);
     * @param speed  blocks per tick of a sliding target, 0 for a fixed one;
     * @param phase  where in its to-and-fro a sliding target starts (fraction of a cycle, before the seed's shift);
     * @param radius radius of its disc.
     */
    public record Target(TargetKind kind, String block, int depth, double across, double speed, double phase, double radius)
    {
        public boolean slides()
        {
            return speed > 0;
        }
    }

    /**
     * The five targets. Two targets that can cross each other never share a depth (the blue ones are at 11 and 12); the two
     * red ones share theirs but never move, 4 blocks apart.
     */
    public static final Target[] TARGETS = {
      new Target(TargetKind.BASCULE, "cible_tir_rouge", 7, -2.0, 0, 0, 0.60),
      new Target(TargetKind.BASCULE, "cible_tir_rouge", 7, 2.0, 0, 0, 0.60),
      new Target(TargetKind.GLISSE, "cible_tir_bleue", 11, 0, 0.10, 0.0, 0.50),
      new Target(TargetKind.GLISSE, "cible_tir_bleue", 12, 0, 0.14, 0.5, 0.50),
      new Target(TargetKind.GLISSE_BASCULE, "cible_tir_or", 15, 0, 0.18, 0.25, 0.35),
    };

    /** The distinct planes the arrows cross, nearest first. */
    public static final int[] PLANES = {7, 11, 12, 15};

    /** The farthest plane: an arrow a block past it has nothing left to hit. */
    public static final int LAST_PLANE = 15;

    /** Ticks of the gold target's cycle, and of its lying-down part. */
    private static final int GOLD_CYCLE = 60;
    private static final int GOLD_DOWN  = 20;

    /**
     * Where a target is at a moment of the game, and whether it stands.
     *
     * @param across its centre across the lane;
     * @param up     standing: only a standing target can be hit;
     * @param tilt   how far it has fallen, 0 standing to 1 lying (for the display, which eases the fall over {@link #FALL} ticks).
     */
    public record State(double across, boolean up, double tilt)
    {
    }

    public static int count()
    {
        return TARGETS.length;
    }

    /**
     * The state of target {@code i} at {@code clock} ticks into the game.
     *
     * @param seed    the game's seed (the red targets' rhythm, every target's starting point);
     * @param lastHit the clock of its last hit in this game, {@link Long#MIN_VALUE} if none.
     */
    public static State state(final int i, final long clock, final long seed, final long lastHit)
    {
        final Target t = TARGETS[i];
        final double across = t.slides() ? RUN * triangle(t.phase() + shift(seed, i) + clock * t.speed() / (4 * RUN)) : t.across();
        double tilt = 0;
        boolean up = true;
        // Knocked down by a hit, for KNOCKED ticks
        if (lastHit != Long.MIN_VALUE && clock >= lastHit && clock < lastHit + KNOCKED)
        {
            up = false;
            tilt = ramp(clock - lastHit, lastHit + KNOCKED - clock);
        }
        // Its own rhythm
        final long[] down = cycleDown(i, clock, seed);
        if (down != null)
        {
            up = false;
            tilt = Math.max(tilt, ramp(clock - down[0], down[1] - clock));
        }
        return new State(across, up, tilt);
    }

    /**
     * The lying-down span of target {@code i}'s own rhythm that holds {@code clock}, as {start, end}, or null when it stands.
     */
    @Nullable
    static long[] cycleDown(final int i, final long clock, final long seed)
    {
        final Target t = TARGETS[i];
        final long upTicks;
        final long downTicks;
        final long offset;
        switch (t.kind())
        {
            case BASCULE ->
            {
                // Both red targets share a rhythm, the second one half a cycle later
                upTicks = 40 + Math.floorMod(mix(seed, 101), 21);
                downTicks = 20 + Math.floorMod(mix(seed, 102), 21);
                final long base = Math.floorMod(mix(seed, 103), upTicks + downTicks);
                offset = base + (i % 2 == 1 ? (upTicks + downTicks) / 2 : 0);
            }
            case GLISSE_BASCULE ->
            {
                upTicks = GOLD_CYCLE - GOLD_DOWN;
                downTicks = GOLD_DOWN;
                offset = Math.floorMod(mix(seed, 200 + i), GOLD_CYCLE);
            }
            default ->
            {
                return null;
            }
        }
        final long period = upTicks + downTicks;
        final long into = Math.floorMod(clock + offset, period);
        if (into < upTicks)
        {
            return null;
        }
        final long start = clock - (into - upTicks);
        return new long[] {start, start + downTicks};
    }

    /** How far a target has fallen, {@code since} ticks into a lying span that ends in {@code left} ticks. */
    private static double ramp(final long since, final long left)
    {
        return Math.min(1.0, Math.min(since + 1, left) / (double) FALL);
    }

    /** The seed's shift of target {@code i}'s starting point, a fraction of a cycle. */
    private static double shift(final long seed, final int i)
    {
        return Math.floorMod(mix(seed, 300 + i), 1000) / 1000.0;
    }

    private static long mix(final long seed, final long salt)
    {
        long z = seed + salt * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * A triangle wave of period 1 between -1 and 1: 1 at 0, -1 at a half.
     */
    static double triangle(final double u)
    {
        final double f = u - Math.floor(u);
        return 4 * Math.abs(f - 0.5) - 1;
    }

    // --- the place -------------------------------------------------------------------------------------------------

    /**
     * The pas de tir nearest to this position, if any block is near enough.
     */
    @Nullable
    public static ArcheryRange find(final ServerLevel level, final BlockPos near)
    {
        final Block marker = KitBlocks.get(BLOCK);
        if (marker == null)
        {
            return null;
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos pos : BlockPos.betweenClosed(near.offset(-14, -5, -14), near.offset(14, 5, 14)))
        {
            final BlockState state = level.getBlockState(pos);
            if (state.is(marker))
            {
                final double d = pos.distSqr(near);
                if (d < bestDistance)
                {
                    bestDistance = d;
                    best = pos.immutable();
                }
            }
        }
        if (best == null)
        {
            return null;
        }
        final Direction facing = level.getBlockState(best).getValue(BlockStateProperties.HORIZONTAL_FACING);
        return new ArcheryRange(best, facing);
    }

    /**
     * The side that is positive across the lane (to the shooter's right).
     */
    public Direction side()
    {
        return dir.getClockWise();
    }

    /** The middle of the pas de tir block, at its bottom: the ground of the lane. */
    public Vec3 base()
    {
        return new Vec3(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5);
    }

    /**
     * The world point at {@code along} blocks ahead of the pas de tir, {@code across} to the right, {@code up} above the ground.
     */
    public Vec3 point(final double along, final double across, final double up)
    {
        return base().add(dir.getStepX() * along + side().getStepX() * across, up, dir.getStepZ() * along + side().getStepZ() * across);
    }

    public double alongOf(final Vec3 p)
    {
        final Vec3 b = base();
        return (p.x - b.x) * dir.getStepX() + (p.z - b.z) * dir.getStepZ();
    }

    public double acrossOf(final Vec3 p)
    {
        final Vec3 b = base();
        return (p.x - b.x) * side().getStepX() + (p.z - b.z) * side().getStepZ();
    }

    /** The yaw that looks down the lane. */
    public float yaw()
    {
        return dir.toYRot();
    }
}
