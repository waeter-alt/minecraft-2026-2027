package fr.kodistan.interregne.world;

import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a tree's trunk and crown are made of, for the route builder's terraforming (see routes.RouteBuilder), which
 * clears whole trees at once. This deliberately listens to no player event: a player breaking one log breaks one log,
 * and an axe mod (Tree Harvester) fells the tree properly, with every log dropped. A handler here once felled the
 * tree with destroyBlock(pos, false), which drops nothing: the player got a single log out of a whole tree.
 */
public final class TreeFelling
{
    /** The giants of the jungle and the old taiga are four logs a level, thirty levels high, branches besides. */
    private static final int MAX_LOGS = 256;
    private static final int MAX_LEAVES = 1200;
    /** The tallest giant mushroom's stem, and how far its cap goes from it. */
    private static final int MUSHROOM_HEIGHT = 14;
    private static final int CAP_REACH = 3;
    /** A leaf lives within this many leaves of a log (vanilla). */
    private static final int LEAF_DISTANCE = 6;

    private TreeFelling()
    {
    }

    /**
     * Adds to logs the whole tree a log belongs to: every log connected to it, trunk and branches. Only the tree's own wood is
     * followed, and only logs that belong to a natural tree ({@link Terrain#treeLog}) or stand in the column of one already
     * found: the stripped post of a hut, a wood block or another species touching the trunk is a player's work and stays
     * (CIT-02: a route felling the tree erased it, dropping nothing).
     */
    public static void trunk(final ServerLevel level, final BlockPos origin, final Set<Long> logs)
    {
        final Block wood = level.getBlockState(origin).getBlock();
        final Deque<BlockPos> queue = new ArrayDeque<>();
        int found = 0;
        if (logs.add(origin.asLong()))
        {
            queue.add(origin.immutable());
        }
        while (!queue.isEmpty() && found < MAX_LOGS)
        {
            final BlockPos at = queue.poll();
            found++;
            for (final BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
            {
                if (!logs.contains(near.asLong()) && level.getBlockState(near).is(wood)
                      && ((near.getX() == at.getX() && near.getZ() == at.getZ()) || Terrain.treeLog(level, near)))
                {
                    logs.add(near.asLong());
                    queue.add(near.immutable());
                }
            }
        }
    }

    /**
     * Adds to blocks the giant mushroom this stem belongs to, stem and cap. Its cap is what tells it from a player's work: a
     * stem with none on top is left out. No wider than the game grows them, so a house in the same blocks beside it stays.
     */
    public static void mushroom(final ServerLevel level, final BlockPos stem, final Set<Long> blocks)
    {
        BlockPos top = stem;
        while (level.getBlockState(top.above()).is(Blocks.MUSHROOM_STEM) && top.getY() - stem.getY() < MUSHROOM_HEIGHT)
        {
            top = top.above();
        }
        final Block cap = level.getBlockState(top.above()).getBlock();
        if (cap != Blocks.RED_MUSHROOM_BLOCK && cap != Blocks.BROWN_MUSHROOM_BLOCK)
        {
            return;
        }
        for (BlockPos at = top; level.getBlockState(at).is(Blocks.MUSHROOM_STEM) && top.getY() - at.getY() < MUSHROOM_HEIGHT; at = at.below())
        {
            blocks.add(at.asLong());
        }
        final Deque<BlockPos> queue = new ArrayDeque<>(List.of(top.above()));
        blocks.add(top.above().asLong());
        while (!queue.isEmpty())
        {
            for (final BlockPos near : around(queue.poll()))
            {
                if (Math.abs(near.getX() - top.getX()) <= CAP_REACH && Math.abs(near.getZ() - top.getZ()) <= CAP_REACH && near.getY() > top.getY() - CAP_REACH
                      && near.getY() <= top.getY() + 1 && level.getBlockState(near).is(cap) && blocks.add(near.asLong()))
                {
                    queue.add(near);
                }
            }
        }
    }

    private static List<BlockPos> around(final BlockPos at)
    {
        final List<BlockPos> out = new ArrayList<>();
        BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)).forEach(near -> out.add(near.immutable()));
        return out;
    }

    /** Adds to nests the wild bee nests that hung on these logs and that no other log beside them holds. */
    public static void nests(final ServerLevel level, final Set<Long> logs, final Set<Long> nests)
    {
        for (final long log : logs)
        {
            for (final Direction dir : Direction.Plane.HORIZONTAL)
            {
                final BlockPos at = BlockPos.of(log).relative(dir);
                if (level.getBlockState(at).is(Blocks.BEE_NEST)
                      && Direction.Plane.HORIZONTAL.stream().map(at::relative).noneMatch(side -> !logs.contains(side.asLong()) && level.getBlockState(side).is(BlockTags.LOGS)))
                {
                    nests.add(at.asLong());
                }
            }
        }
    }

    /**
     * Adds to leaves every natural leaf that the removal of these logs leaves hanging from nothing: the game's own
     * rule (a leaf lives within six leaves of a log), worked out at once instead of waiting for the leaves to decay.
     * A leaf that another tree still holds stays, so felling one tree never strips its neighbours.
     */
    public static void orphans(final ServerLevel level, final Set<Long> logs, final Set<Long> leaves)
    {
        // Every leaf the felled logs could have been holding
        final Map<Long, Integer> distance = new HashMap<>();
        Deque<BlockPos> ring = new ArrayDeque<>();
        for (final long packed : logs)
        {
            ring.add(BlockPos.of(packed));
        }
        for (int reach = 0; reach < LEAF_DISTANCE && !ring.isEmpty() && distance.size() < MAX_LEAVES; reach++)
        {
            final Deque<BlockPos> next = new ArrayDeque<>();
            for (final BlockPos from : ring)
            {
                for (final Direction dir : Direction.values())
                {
                    final BlockPos near = from.relative(dir);
                    final BlockState state = level.getBlockState(near);
                    if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT) && distance.putIfAbsent(near.asLong(), LEAF_DISTANCE + 1) == null)
                    {
                        next.add(near);
                    }
                }
            }
            ring = next;
        }
        // How far each one now is from a log that stays, directly or through leaves outside the set
        for (final Map.Entry<Long, Integer> entry : distance.entrySet())
        {
            final BlockPos pos = BlockPos.of(entry.getKey());
            int best = LEAF_DISTANCE + 1;
            for (final Direction dir : Direction.values())
            {
                final BlockPos near = pos.relative(dir);
                final long packed = near.asLong();
                if (logs.contains(packed) || distance.containsKey(packed))
                {
                    continue;
                }
                final BlockState state = level.getBlockState(near);
                if (state.is(BlockTags.LOGS))
                {
                    best = 1;
                }
                else if (state.getBlock() instanceof LeavesBlock)
                {
                    best = Math.min(best, state.getValue(LeavesBlock.DISTANCE) + 1);
                }
            }
            entry.setValue(best);
        }
        for (int d = 1; d < LEAF_DISTANCE; d++)
        {
            for (final Map.Entry<Long, Integer> entry : distance.entrySet())
            {
                if (entry.getValue() != d)
                {
                    continue;
                }
                final BlockPos pos = BlockPos.of(entry.getKey());
                for (final Direction dir : Direction.values())
                {
                    distance.computeIfPresent(pos.relative(dir).asLong(), (key, old) -> Math.min(old, entry.getValue() + 1));
                }
            }
        }
        for (final Map.Entry<Long, Integer> entry : distance.entrySet())
        {
            if (entry.getValue() > LEAF_DISTANCE)
            {
                leaves.add(entry.getKey());
            }
        }
    }

    /**
     * Same question as {@link #orphans}, for a caller that fells many trees in the same tick (a path laid at once): the distance
     * a leaf carries is only brought up to date by the game over the next ticks, so right after a neighbour fell it still tells
     * of a log that is gone. Here nothing is read from it: every distance is counted again from the logs that stand.
     *
     * @param removed the logs and leaves about to go
     * @param leaves  receives every natural leaf that nothing holds without them
     */
    public static void unheld(final ServerLevel level, final Set<Long> removed, final Set<Long> leaves)
    {
        // The leaves the removal may leave hanging, then those through which a log further off may hold them
        final Map<Long, Integer> reached = new HashMap<>();
        final Set<Long> natural = new HashSet<>();
        Set<Long> held = new HashSet<>();
        Collection<Long> ring = removed;
        for (int reach = 1; reach <= 2 * LEAF_DISTANCE && !ring.isEmpty(); reach++)
        {
            final List<Long> next = new ArrayList<>();
            for (final long from : ring)
            {
                for (final Direction dir : Direction.values())
                {
                    final long near = BlockPos.offset(from, dir);
                    if (removed.contains(near))
                    {
                        continue;
                    }
                    final BlockPos pos = BlockPos.of(near);
                    final boolean known = level.isLoaded(pos);
                    final BlockState state = known ? level.getBlockState(pos) : null;
                    if (!known || state.is(BlockTags.LOGS))
                    {
                        // What is not loaded may be a log: better a leaf too many than a neighbour stripped
                        if (reach > 1)
                        {
                            held.add(from);
                        }
                    }
                    else if (reach < 2 * LEAF_DISTANCE && state.getBlock() instanceof LeavesBlock && reached.putIfAbsent(near, reach) == null)
                    {
                        next.add(near);
                        if (reach <= LEAF_DISTANCE && !state.getValue(LeavesBlock.PERSISTENT))
                        {
                            natural.add(near);
                        }
                    }
                }
            }
            ring = next;
        }
        // Leaf after leaf from the logs that stand
        for (int d = 1; d <= LEAF_DISTANCE && !held.isEmpty(); d++)
        {
            final Set<Long> next = new HashSet<>();
            for (final long at : held)
            {
                if (reached.remove(at) == null)
                {
                    continue;
                }
                natural.remove(at);
                for (final Direction dir : Direction.values())
                {
                    final long near = BlockPos.offset(at, dir);
                    if (reached.containsKey(near))
                    {
                        next.add(near);
                    }
                }
            }
            held = next;
        }
        leaves.addAll(natural);
    }
}
