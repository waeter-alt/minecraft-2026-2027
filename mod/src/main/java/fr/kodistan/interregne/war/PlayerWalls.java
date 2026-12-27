package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.walls.WallRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Players' walls in an assault, in the world (rules in {@link WallPierce}): what counts as a player's block, the one
 * corridor the troops cut toward each target, the blows and the charge, and the record of every block broken so
 * that "Tout reconstruire" puts it back (kept in {@link WarRuinsData}, across restarts).
 * <p>
 * A broken block drops nothing (it cannot be picked up and rebuilt twice). A container's contents still spill where
 * it stood, as they do when a building falls: the restored chest comes back empty (to be confirmed by Duncan).
 */
public final class PlayerWalls
{
    /** A corridor nobody worked on for this long is given up: the next stuck troop plans a new one. */
    private static final int CORRIDOR_IDLE = 20 * 10;
    /** A troop that cannot reach its corridor's front in this long leaves it. */
    static final int APPROACH_GIVE_UP = 20 * 10;
    /** Close enough to hit the block, horizontally (squared) and vertically. */
    private static final double REACH_SQ = 2.4D * 2.4D;
    private static final double REACH_Y = 2.6D;
    private static final int BLOW_EVERY = 10;
    private static final int UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Per defender colony id: the corridor of each target (keyed by the target the troops were sent to). */
    private static final Map<Integer, Map<BlockPos, Corridor>> CORRIDORS = new HashMap<>();

    private PlayerWalls()
    {
    }

    /** The corridor cut toward one target: the blocks to break in order, and where to stand for each. */
    static final class Corridor
    {
        final int defender;
        final List<BlockPos> blocks;
        final List<BlockPos> stands;
        int next;
        double progress;
        long touched;
        long worked = -1;
        int fuse = -1;
        boolean done;

        Corridor(final int defender, final List<BlockPos> blocks, final List<BlockPos> stands, final long now)
        {
            this.defender = defender;
            this.blocks = blocks;
            this.stands = stands;
            this.touched = now;
        }
    }

    /** What a spot holds, for the corridor: a player's block, natural terrain, a kept block (building, rampart, road) or nothing. */
    static WallPierce.Cell cell(final ServerLevel level, final BlockPos pos, final Kept kept)
    {
        final BlockState state = level.getBlockState(pos);
        if (state.getFluidState().is(Fluids.LAVA) || state.getFluidState().is(Fluids.FLOWING_LAVA))
        {
            return WallPierce.Cell.NATURAL;
        }
        if (state.isAir() || state.getCollisionShape(level, pos).isEmpty())
        {
            return WallPierce.Cell.FREE;
        }
        if (kept.covers(pos))
        {
            return WallPierce.Cell.KEPT;
        }
        if (!playerBlock(level, pos, state))
        {
            return WallPierce.Cell.NATURAL;
        }
        return RouteRegistry.get(level.getServer()).roadBlock(pos, state) ? WallPierce.Cell.KEPT : WallPierce.Cell.PLAYER;
    }

    /** Built by a player: man-made ({@link WarAssaults#isDesignedBlock}) and no natural tree; obsidian too (Duncan: nothing unbreakable). */
    static boolean playerBlock(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN))
        {
            return true;
        }
        if (!WarAssaults.isDesignedBlock(state))
        {
            return false;
        }
        if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT))
        {
            return false;
        }
        return !(state.is(BlockTags.LOGS) && Terrain.treeLog(level, pos));
    }

    /** What a corridor never cuts: the defender's buildings and its rampart (breached by the assault itself, elsewhere). */
    record Kept(List<net.minecraft.world.phys.AABB> boxes, @Nullable WallRegistry.Wall wall)
    {
        static Kept of(final ServerLevel level, final IColony defender)
        {
            final List<net.minecraft.world.phys.AABB> boxes = new ArrayList<>();
            for (final IBuilding building : defender.getBuildingManager().getBuildings().values())
            {
                final BlockPos a = building.getCorners().getA();
                final BlockPos b = building.getCorners().getB();
                boxes.add(new net.minecraft.world.phys.AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                  Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1));
            }
            return new Kept(boxes, WallRegistry.get(level.getServer()).of(defender));
        }

        boolean covers(final BlockPos pos)
        {
            if (wall != null && wall.ground().containsKey(WallRegistry.cell(pos.getX(), pos.getZ())))
            {
                return true;
            }
            for (final net.minecraft.world.phys.AABB box : boxes)
            {
                if (box.contains(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D))
                {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * The corridor a stuck troop joins: the one already cut toward its target if someone still works on it (one
     * corridor only), else a new one from where it stands to {@code goal}. Null when the straight line holds no
     * player's block (a cliff, a building, nothing at all): the old way (walk round, teleport) goes on.
     */
    @Nullable
    static Corridor corridorFor(final AssaultTroop troop, final BlockPos goal)
    {
        final IColony defender = troop.getColony();
        if (defender == null || !(troop.level() instanceof ServerLevel level))
        {
            return null;
        }
        final long now = level.getGameTime();
        final BlockPos target = WarAssaults.assignedTarget(troop);
        final BlockPos key = target != null ? target : goal;
        final Map<BlockPos, Corridor> corridors = CORRIDORS.computeIfAbsent(defender.getID(), k -> new HashMap<>());
        final Corridor existing = corridors.get(key);
        if (existing != null && !existing.done && now - existing.touched < CORRIDOR_IDLE)
        {
            return existing;
        }
        final Corridor planned = plan(level, defender, troop.blockPosition(), goal, now);
        if (planned == null)
        {
            return null;
        }
        corridors.put(key, planned);
        return planned;
    }

    @Nullable
    static Corridor plan(final ServerLevel level, final IColony defender, final BlockPos from, final BlockPos goal, final long now)
    {
        final Kept kept = Kept.of(level, defender);
        final WallPierce.Plan plan = WallPierce.plan(from.getX(), from.getY(), from.getZ(), goal.getX(), goal.getZ(),
          (x, y, z) -> cell(level, new BlockPos(x, y, z), kept));
        if (!plan.pierces())
        {
            return null;
        }
        final List<BlockPos> blocks = new ArrayList<>();
        final List<BlockPos> stands = new ArrayList<>();
        for (int i = 0; i < plan.blocks().size(); i++)
        {
            final int[] b = plan.blocks().get(i);
            final int[] s = plan.columns().get(plan.standAt().get(i));
            blocks.add(new BlockPos(b[0], b[1], b[2]));
            stands.add(new BlockPos(s[0], s[1], s[2]));
        }
        return new Corridor(defender.getID(), blocks, stands, now);
    }

    /** The assault on this colony is over: its corridors are forgotten (what they broke stays recorded). */
    static void forget(final int defender)
    {
        CORRIDORS.remove(defender);
    }

    static void forgetAll()
    {
        CORRIDORS.clear();
    }

    /** Outcome of a troop's tick on its corridor. */
    enum Step
    {
        /** Working: walking to the front, battering, or waiting for the charge. */
        WORKING,
        /** Nothing left to break: the troop walks on as usual. */
        DONE,
        /** It could not reach the front: it leaves the corridor. */
        UNREACHABLE
    }

    /**
     * One tick of a troop on its corridor: walk to where the next block is hit from, batter it (the cracks grow,
     * the clock stands still) until it gives way, or, the assault's delay used up, light the charge that opens the
     * rest at once.
     */
    static Step step(final AssaultTroop troop, final Corridor corridor, final long approachSince)
    {
        final ServerLevel level = (ServerLevel) troop.level();
        final long now = level.getGameTime();
        corridor.touched = now;
        final Kept kept = Kept.of(level, troop.getColony());
        while (corridor.next < corridor.blocks.size() && cell(level, corridor.blocks.get(corridor.next), kept) != WallPierce.Cell.PLAYER)
        {
            corridor.next++;
            corridor.progress = 0;
        }
        if (corridor.next >= corridor.blocks.size())
        {
            corridor.done = true;
            return Step.DONE;
        }
        final BlockPos block = corridor.blocks.get(corridor.next);
        final BlockPos stand = corridor.stands.get(corridor.next);
        final long delay = WarAssaults.wallDelay(troop.getColony());
        if (corridor.fuse >= 0 || WallPierce.charged(delay))
        {
            if (corridor.fuse < 0)
            {
                corridor.fuse = WallPierce.FUSE;
                level.playSound(null, block, SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1.5F, 1.0F);
            }
            if (corridor.worked != now)
            {
                corridor.worked = now;
                corridor.fuse--;
                level.sendParticles(ParticleTypes.SMOKE, block.getX() + 0.5D, block.getY() + 0.5D, block.getZ() + 0.5D, 4, 0.2D, 0.2D, 0.2D, 0.01D);
                if (corridor.fuse <= 0)
                {
                    blowRest(level, troop.getColony(), corridor, kept);
                    return Step.DONE;
                }
            }
            return Step.WORKING;
        }
        final double dx = troop.getX() - (block.getX() + 0.5D);
        final double dz = troop.getZ() - (block.getZ() + 0.5D);
        if (dx * dx + dz * dz > REACH_SQ || Math.abs(troop.getY() - block.getY()) > REACH_Y)
        {
            if (now - approachSince > APPROACH_GIVE_UP)
            {
                return Step.UNREACHABLE;
            }
            if (troop.getNavigation().isDone())
            {
                troop.getNavigation().moveTo(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D, 1.1D);
            }
            return Step.WORKING;
        }
        troop.getNavigation().stop();
        troop.getLookControl().setLookAt(block.getX() + 0.5D, block.getY() + 0.5D, block.getZ() + 0.5D);
        if (corridor.worked == now)
        {
            // Another troop at the front already hit it this tick: one blow per tick, however many stand there
            return Step.WORKING;
        }
        corridor.worked = now;
        WarAssaults.wallWork(troop.getColony(), now);
        final BlockState state = level.getBlockState(block);
        final int needed = breakTicks(level, block, state);
        corridor.progress += WallPierce.speed(delay);
        if (now % BLOW_EVERY == 0)
        {
            troop.swing(InteractionHand.MAIN_HAND);
            level.levelEvent(2001, block, Block.getId(state));
            level.playSound(null, block, state.getSoundType(level, block, troop).getHitSound(), SoundSource.HOSTILE, 1.5F, 0.7F);
        }
        if (corridor.progress >= needed)
        {
            level.destroyBlockProgress(crackId(block), block, -1);
            level.playSound(null, block, state.getSoundType(level, block, troop).getBreakSound(), SoundSource.HOSTILE, 1.5F, 0.8F);
            breakBlock(level, troop.getColony(), block);
            WarAssaults.resyncRuins(level, troop.getColony());
            corridor.next++;
            corridor.progress = 0;
        }
        else
        {
            level.destroyBlockProgress(crackId(block), block, (int) Math.min(9, corridor.progress * 10 / needed));
        }
        return Step.WORKING;
    }

    /** How long this block holds, by its hardness and whether a pickaxe is needed (see {@link WallPierce#breakTicks}). */
    public static int breakTicks(final ServerLevel level, final BlockPos pos, final BlockState state)
    {
        return WallPierce.breakTicks(state.getDestroySpeed(level, pos), !state.is(BlockTags.MINEABLE_WITH_PICKAXE));
    }

    private static int crackId(final BlockPos pos)
    {
        return 0x5A000000 ^ (int) pos.asLong();
    }

    /** The charge: everything left of the corridor goes at once, in a blast that hurts nobody and leaves the terrain alone. */
    private static void blowRest(final ServerLevel level, final IColony defender, final Corridor corridor, final Kept kept)
    {
        final BlockPos first = corridor.blocks.get(corridor.next);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, first.getX() + 0.5D, first.getY() + 0.5D, first.getZ() + 0.5D, 1, 0, 0, 0, 0);
        level.playSound(null, first, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.0F, 0.9F);
        for (int i = corridor.next; i < corridor.blocks.size(); i++)
        {
            final BlockPos pos = corridor.blocks.get(i);
            if (cell(level, pos, kept) == WallPierce.Cell.PLAYER)
            {
                breakBlock(level, defender, pos);
                level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 1, 0, 0, 0, 0);
            }
        }
        corridor.next = corridor.blocks.size();
        corridor.done = true;
        WarAssaults.resyncRuins(level, defender);
    }

    /**
     * Breaks one player's block for good, recorded for "Tout reconstruire": nothing drops. What hung on it (a torch,
     * the other half of a door or a bed) falls with it, recorded too.
     */
    public static void breakBlock(final ServerLevel level, final IColony defender, final BlockPos pos)
    {
        final String key = RegionalTreasury.keyOf(defender);
        final WarRuinsData data = WarRuinsData.get(level);
        final BlockState state = level.getBlockState(pos);
        if (state.isAir())
        {
            return;
        }
        data.addBroken(key, record(level, pos, state, WarRuinsData.PIERCED, 0L, 0));
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE);
        for (final Direction dir : Direction.values())
        {
            final BlockPos near = pos.relative(dir);
            final BlockState hung = level.getBlockState(near);
            if (!hung.isAir() && WarAssaults.isDesignedBlock(hung)
                  && hung.updateShape(dir.getOpposite(), Blocks.AIR.defaultBlockState(), level, near, pos).isAir())
            {
                data.addBroken(key, record(level, near, hung, WarRuinsData.PIERCED, 0L, 0));
                level.setBlock(near, Blocks.AIR.defaultBlockState(), UPDATE);
            }
        }
        Blocks.AIR.defaultBlockState().updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
    }

    /** Records a block a fallen building or a breach is about to lose (the sweep removes it), to be put back later. */
    static void recordSwept(final ServerLevel level, final IColony defender, final BlockPos pos, final int kind, final BlockPos hut, final int buildingLevel)
    {
        recordSwept(level, defender, pos, kind, hut, buildingLevel, false);
    }

    /**
     * @param contenu whether a chest goes into the record with what it holds, emptied here: it comes back full, and nothing
     *                falls on the ground meanwhile (the tutorial's defeat costs nothing)
     */
    static void recordSwept(final ServerLevel level, final IColony defender, final BlockPos pos, final int kind, final BlockPos hut, final int buildingLevel,
      final boolean contenu)
    {
        final BlockState state = level.getBlockState(pos);
        if (state.isAir())
        {
            return;
        }
        WarRuinsData.Broken block = record(level, pos, state, kind, hut.asLong(), buildingLevel);
        if (contenu && coffre(level, pos))
        {
            final BlockEntity be = level.getBlockEntity(pos);
            block = new WarRuinsData.Broken(block.pos(), block.state(), be.saveWithId(level.registryAccess()), kind, hut.asLong(), buildingLevel);
            net.minecraft.world.Clearable.tryClear(be);
            be.setChanged();
        }
        WarRuinsData.get(level).addBroken(RegionalTreasury.keyOf(defender), block);
    }

    /** A chest, a barrel, a furnace: not the town's own racks, which stay standing. */
    static boolean coffre(final ServerLevel level, final BlockPos pos)
    {
        return level.getBlockEntity(pos) instanceof net.minecraft.world.Container
                 && !(level.getBlockEntity(pos) instanceof com.minecolonies.api.tileentities.AbstractTileEntityRack);
    }

    private static WarRuinsData.Broken record(final ServerLevel level, final BlockPos pos, final BlockState state, final int kind, final long hut,
      final int buildingLevel)
    {
        CompoundTag entity = null;
        final BlockEntity be = level.getBlockEntity(pos);
        if (be != null)
        {
            entity = be.saveWithoutMetadata(level.registryAccess());
            // What it held spills where it stood: putting it back too would hand it out twice
            entity.remove("Items");
        }
        return new WarRuinsData.Broken(pos.asLong(), NbtUtils.writeBlockState(state), entity, kind, hut, buildingLevel);
    }

    /**
     * Puts back the recorded blocks of one kind (and building), each where nothing has been built since: a spot the
     * player filled is left as it is. Full blocks first, from the bottom up, then what hangs on them. Forgets them all.
     *
     * @return how many were put back
     */
    public static int restore(final ServerLevel level, final IColony colony, final int kind, final BlockPos hut, final int buildingLevel)
    {
        final String key = RegionalTreasury.keyOf(colony);
        final WarRuinsData data = WarRuinsData.get(level);
        final List<WarRuinsData.Broken> all = data.brokenOf(key, kind, hut.asLong());
        final List<WarRuinsData.Broken> todo = new ArrayList<>();
        for (final WarRuinsData.Broken block : all)
        {
            if (kind != WarRuinsData.BUILDING || block.level() == buildingLevel)
            {
                todo.add(block);
            }
        }
        final var blocks = level.holderLookup(Registries.BLOCK);
        final List<BlockState> states = new ArrayList<>();
        for (final WarRuinsData.Broken block : todo)
        {
            states.add(NbtUtils.readBlockState(blocks, block.state()));
        }
        final List<Integer> order = new ArrayList<>();
        for (int i = 0; i < todo.size(); i++)
        {
            order.add(i);
        }
        order.sort(Comparator.<Integer>comparingInt(i -> states.get(i).isCollisionShapeFullBlock(level, BlockPos.of(todo.get(i).pos())) ? 0 : 1)
          .thenComparingInt(i -> BlockPos.of(todo.get(i).pos()).getY()));
        int restored = 0;
        for (final int i : order)
        {
            final BlockPos pos = BlockPos.of(todo.get(i).pos());
            final BlockState now = level.getBlockState(pos);
            final CompoundTag entity = todo.get(i).entity();
            if (!now.isAir() && !now.canBeReplaced())
            {
                rendre(level, pos, states.get(i), entity);
                continue;
            }
            level.setBlock(pos, states.get(i), UPDATE);
            final BlockEntity be = entity == null ? null : level.getBlockEntity(pos);
            if (be != null)
            {
                be.loadWithComponents(entity, level.registryAccess());
                be.setChanged();
            }
            restored++;
        }
        // A building rebuilt at another level keeps none of the old one's blocks: they are forgotten with the rest
        data.removeBroken(key, kind == WarRuinsData.BUILDING ? all : todo);
        return restored;
    }

    /** A recorded chest whose spot is taken: into the plan's own chest there if it is the same block, else at its feet. */
    private static void rendre(final ServerLevel level, final BlockPos pos, final BlockState avant, @Nullable final CompoundTag entity)
    {
        if (entity == null || !entity.contains("Items"))
        {
            return;
        }
        if (level.getBlockState(pos).is(avant.getBlock()) && level.getBlockEntity(pos) instanceof final net.minecraft.world.Container la && la.isEmpty())
        {
            level.getBlockEntity(pos).loadWithComponents(entity, level.registryAccess());
            level.getBlockEntity(pos).setChanged();
            return;
        }
        final BlockEntity be = BlockEntity.loadStatic(pos, avant, entity.copy(), level.registryAccess());
        if (be instanceof final net.minecraft.world.Container contenu)
        {
            net.minecraft.world.Containers.dropContents(level, pos.above(), contenu);
        }
    }

    /** How many pierced blocks of this colony wait to be put back. */
    public static int pierced(final ServerLevel level, final IColony colony)
    {
        return WarRuinsData.get(level).brokenOf(RegionalTreasury.keyOf(colony), WarRuinsData.PIERCED, 0L).size();
    }

    /**
     * What putting back so many pierced blocks costs, added to "Tout reconstruire": the decorations' rate (one
     * Couronne per so many blocks), at least one Couronne (rate to be confirmed by Duncan).
     */
    public static long piercedPrice(final int blocks)
    {
        if (blocks <= 0)
        {
            return 0;
        }
        final int per = Config.DECORATION_BLOCKS_PER_COURONNE.get();
        return Math.max(1, (blocks + per - 1) / per);
    }
}
