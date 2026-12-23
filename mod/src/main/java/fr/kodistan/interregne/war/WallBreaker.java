package fr.kodistan.interregne.war;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * One troop facing players' walls on its way to {@code goal} (rules in {@link WallPierce}). Asked by its goal every
 * tick it marches: once a second it checks whether the way round is a maze (more than twice the straight line), there
 * is no way at all, or it has not moved for 3 s; then, if the straight line holds a player's block, it joins the
 * target's corridor ({@link PlayerWalls#corridorFor}) and takes over the troop's movement until the corridor is open.
 * While it does, the stuck handler's teleport is held back ({@link #holdsTeleport}): troops break player walls, they
 * no longer jump through them. Against natural terrain nothing changes.
 */
public final class WallBreaker
{
    private static final int CHECK_EVERY = 20;
    /** Not moved by a block in this long: stuck. */
    private static final int STILL = 20 * 3;
    /** Nothing to cut here: not looked at again for this long. */
    private static final int COOLDOWN = 20 * 5;

    private final AssaultTroop troop;
    @Nullable
    private PlayerWalls.Corridor corridor;
    private long lastCall = Long.MIN_VALUE;
    private long cooldownUntil;
    private Vec3 lastPos;
    private long stillSince;
    private long approachSince;

    WallBreaker(final AssaultTroop troop)
    {
        this.troop = troop;
    }

    /** Whether the troop is on a corridor: its march is the corridor's, and the stuck handler must not teleport it. */
    public boolean holdsTeleport()
    {
        return corridor != null;
    }

    /**
     * Called by the troop's goal instead of a plain march toward {@code goal}.
     *
     * @return true while the corridor drives the troop (the goal must not march it)
     */
    public boolean handles(final BlockPos goal)
    {
        if (troop.level().isClientSide || troop.getColony() == null)
        {
            return false;
        }
        final long now = troop.level().getGameTime();
        if (now - lastCall > 5)
        {
            lastPos = null;
        }
        lastCall = now;
        if (corridor != null)
        {
            final PlayerWalls.Step step = PlayerWalls.step(troop, corridor, approachSince);
            if (step == PlayerWalls.Step.WORKING)
            {
                if (isAtFront())
                {
                    approachSince = now;
                }
                return true;
            }
            if (step == PlayerWalls.Step.UNREACHABLE)
            {
                cooldownUntil = now + COOLDOWN;
            }
            corridor = null;
            lastPos = null;
            return false;
        }
        if (lastPos == null || troop.position().distanceToSqr(lastPos) > 1.0D)
        {
            lastPos = troop.position();
            stillSince = now;
        }
        if (now < cooldownUntil || (now + troop.getId()) % CHECK_EVERY != 0)
        {
            return false;
        }
        final double straight = horizontal(goal);
        if (straight < WallPierce.MIN_STRAIGHT)
        {
            return false;
        }
        if (!(now - stillSince >= STILL || mazeOrNoWay(goal, straight)))
        {
            return false;
        }
        corridor = PlayerWalls.corridorFor(troop, goal);
        if (corridor == null)
        {
            cooldownUntil = now + COOLDOWN;
            return false;
        }
        approachSince = now;
        troop.getNavigation().stop();
        return true;
    }

    /** Rule 2, on the path the navigator found: too long a way round, or none that gets there. */
    private boolean mazeOrNoWay(final BlockPos goal, final double straight)
    {
        final Path path = troop.getNavigation().getPath();
        if (path == null || path.getNodeCount() == 0)
        {
            return false;
        }
        final Node end = path.getEndNode();
        final double endToGoal = end == null ? 0 : Math.sqrt(Math.pow(end.x - goal.getX(), 2) + Math.pow(end.z - goal.getZ(), 2));
        if (!path.canReach() && endToGoal > 2.5D)
        {
            return true;
        }
        final int left = path.getNodeCount() - path.getNextNodeIndex();
        return WallPierce.detourTooLong(left + endToGoal, straight);
    }

    private boolean isAtFront()
    {
        final PlayerWalls.Corridor c = corridor;
        if (c == null || c.next >= c.blocks.size())
        {
            return false;
        }
        final BlockPos block = c.blocks.get(c.next);
        return horizontal(block) < 2.5D;
    }

    private double horizontal(final BlockPos pos)
    {
        final double dx = troop.getX() - (pos.getX() + 0.5D);
        final double dz = troop.getZ() - (pos.getZ() + 0.5D);
        return Math.sqrt(dx * dx + dz * dz);
    }
}
