package fr.kodistan.interregne.colony;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IServerWorkOrder;
import fr.kodistan.interregne.terrain.Terrassier;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Places a work order's blueprint for free, one step per call, reporting each placed block to its construction site.
 * Block handling mirrors MineColonies' CreativeBuildingStructureHandler (GPL-3.0).
 * <p>
 * The plan's ground ({@code structurize:blocksolidsubstitution}, nearly the whole ground layer of MineColonies plans) keeps
 * the ground the automatic terraforming has just laid: Structurize would put there the block world generation gives that
 * exact spot, plain or coarse dirt under a terrace, which made the brown plates around the buildings (terraformation v2,
 * B1). See {@link #solPour}.
 */
public class InstantBuildHandler extends CreativeStructureHandler
{
    @Nullable
    private final IBuilding        building;
    private final ConstructionSite site;
    /** The skin of the place, by 4 × 4 cell, read once per placement. */
    private final Map<Long, BlockState> peaux = new HashMap<>();

    public InstantBuildHandler(
      final Level world,
      final Blueprint blueprint,
      final IColony colony,
      final IServerWorkOrder order,
      @Nullable final IBuilding building,
      final ConstructionSite site)
    {
        super(world, order.getLocation(), blueprint, order.getRotationMirror(), true);
        this.building = building;
        this.site = site;
    }

    /**
     * One step per call: the construction site decides how many calls happen each tick.
     */
    @Override
    public int getStepsPerCall()
    {
        return 1;
    }

    @Override
    public void triggerSuccess(final BlockPos pos, final List<ItemStack> list, final boolean placement)
    {
        super.triggerSuccess(pos, list, placement);
        final BlockPos worldPos = getProgressPosInWorld(pos);
        if (building != null)
        {
            building.registerBlockPosition(getBluePrint().getBlockState(pos), worldPos, getWorld());
        }
        if (placement)
        {
            site.onBlockPlaced(worldPos);
        }
    }

    @Override
    public BlockState getSolidBlockForPos(final BlockPos worldPos, final Function<BlockPos, BlockState> virtualBlocks)
    {
        return solPour(getWorld(), worldPos, virtualBlocks, peaux);
    }

    @Override
    public boolean shouldBlocksBeConsideredEqual(final BlockState state1, final BlockState state2)
    {
        return memeBloc(state1, state2, () -> super.shouldBlocksBeConsideredEqual(state1, state2));
    }

    /**
     * {@code planned} is the plan's block (its ground already resolved), {@code current} the world's. Shared with the
     * GameTests, which place plans with Structurize's creative handler.
     */
    public static boolean memeBloc(final BlockState planned, final BlockState current, final java.util.function.BooleanSupplier sinon)
    {
        final Block block1 = planned.getBlock();
        final Block block2 = current.getBlock();

        if (block1 == Blocks.FLOWER_POT || block2 == Blocks.FLOWER_POT)
        {
            return block1 == block2;
        }
        // Dirt asked where grass grows: the grass stays. Grass asked where bare dirt lies is put (the plan's ground skin)
        if (block1 == Blocks.DIRT && block2 == Blocks.GRASS_BLOCK)
        {
            return true;
        }
        if (block1 == Blocks.GRASS_BLOCK && nue(current))
        {
            return false;
        }
        // A rack, chest or hut block already in place stays as it is: its contents differ from the plan's, so Structurize
        // would break it and put a fresh one, spilling what it held on the ground (every warehouse upgrade did)
        if (block1 == block2 && planned.hasBlockEntity())
        {
            return true;
        }
        return sinon.getAsBoolean();
    }

    /**
     * The block for one of the plan's ground cells (terraformation v2, 2.3):
     * <ul>
     *   <li>natural full ground already there is kept (the skin and the soil the terraforming just laid, the rock of a
     *   deep cut), unless it is bare dirt left open to the sky by the plan: that one takes the skin of the place;</li>
     *   <li>otherwise (air, water, a plant, a player's block), the skin of the place where the plan leaves the cell open to
     *   the sky, dirt where the plan covers it.</li>
     * </ul>
     * The blocks the plan names itself never come through here and stay the plan's.
     *
     * @param plan  the plan's block at a world position, null outside the plan (Structurize's function)
     * @param peaux cache of the skin of the place, per placement
     */
    public static BlockState solPour(final Level level, final BlockPos pos, final Function<BlockPos, BlockState> plan, final Map<Long, BlockState> peaux)
    {
        final BlockState monde = level.getBlockState(pos);
        final boolean ouvert = ouvert(level, pos.above(), plan.apply(pos.above()));
        if (solNaturel(level, pos, monde))
        {
            return ouvert && nue(monde) ? peau(level, pos, peaux) : monde;
        }
        return ouvert ? peau(level, pos, peaux) : Blocks.DIRT.defaultBlockState();
    }

    /**
     * After the plan: the ground it left bare takes the skin of the place. MineColonies plans sink part of their ground one
     * block under the plateau P (an empty cell at P over a ground or "keep" cell at P − 1): the grass the terraforming laid
     * at P is cleared and the soil under it shows, in straight lines along the plan (B1, the brown plates of screen 2).
     * Covered: bare dirt under an empty cell of the plan, when the cell under it is outside the plan or one of its ground or
     * "keep what is there" cells; and bare dirt left by the world in an empty or "keep" cell open to the sky.
     *
     * @return the blocks changed
     */
    public static int habiller(final Level level, final Blueprint plan, final Function<BlockPos, BlockPos> versMonde, final Map<Long, BlockState> peaux)
    {
        final BlockState[] palette = plan.getPalette();
        final short[][][] structure = plan.getStructure();
        final Block garder = com.ldtteam.structurize.blocks.ModBlocks.blockSubstitution.get();
        int n = 0;
        for (int y = 0; y < plan.getSizeY(); y++)
        {
            for (int z = 0; z < plan.getSizeZ(); z++)
            {
                for (int x = 0; x < plan.getSizeX(); x++)
                {
                    final BlockState c = palette[structure[y][z][x]];
                    final boolean ouverte = y + 1 == plan.getSizeY() || palette[structure[y + 1][z][x]].isAir();
                    // Une case vide ou « garder » du plan ne remplace pas la terre du monde qui s'y trouve : elle reste nue
                    if ((c.isAir() || c.is(garder)) && ouverte)
                    {
                        n += habiller(level, versMonde.apply(new BlockPos(x, y, z)), peaux);
                    }
                    if (c.isAir() && (y == 0 || sol(palette[structure[y - 1][z][x]])))
                    {
                        n += habiller(level, versMonde.apply(new BlockPos(x, y - 1, z)), peaux);
                    }
                }
            }
        }
        return n;
    }

    private static int habiller(final Level level, final BlockPos at, final Map<Long, BlockState> peaux)
    {
        if (nue(level.getBlockState(at)) && ouvert(level, at.above(), null))
        {
            level.setBlock(at, peau(level, at, peaux), Block.UPDATE_CLIENTS);
            return 1;
        }
        return 0;
    }

    /** A ground cell of the plan ({@code blocksolidsubstitution}) or a "keep what is there" one ({@code blocksubstitution}). */
    private static boolean sol(final BlockState s)
    {
        return s.is(com.ldtteam.structurize.blocks.ModBlocks.blockSolidSubstitution.get()) || s.is(com.ldtteam.structurize.blocks.ModBlocks.blockSubstitution.get());
    }

    @Override
    public boolean isStackFree(@Nullable final ItemStack itemStack)
    {
        return itemStack == null
                 || itemStack.isEmpty()
                 || itemStack.is(ItemTags.LEAVES)
                 || itemStack.getItem() == ModBlocks.blockDecorationPlaceholder.asItem();
    }

    @Override
    public void onCompletion()
    {
        super.onCompletion();
        habiller(getWorld(), getBluePrint(), this::getProgressPosInWorld, peaux);
        site.onPlacementComplete();
    }

    /** Bare dirt: plain, coarse or rooted (what {@code dev.ControleBati} counts as "terre nue"). */
    private static boolean nue(final BlockState s)
    {
        return s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT);
    }

    private static boolean solNaturel(final Level level, final BlockPos pos, final BlockState s)
    {
        return !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && Terrain.natural(s) && s.isCollisionShapeFullBlock(level, pos);
    }

    /** The cell above is open to the sky: air or a plant in the plan (or in the world, outside the plan). */
    private static boolean ouvert(final Level level, final BlockPos pos, @Nullable final BlockState planifie)
    {
        BlockState s = planifie;
        if (s == null || s.is(com.ldtteam.structurize.blocks.ModBlocks.blockSubstitution.get()))
        {
            s = level.getBlockState(pos);
        }
        return s.isAir() || !s.blocksMotion() && s.getFluidState().isEmpty() && !s.is(Blocks.SNOW);
    }

    /** The skin the ground around wears (grass, sand, snow…), read on the columns up to 4 away, grass when nothing says. */
    private static BlockState peau(final Level level, final BlockPos pos, final Map<Long, BlockState> peaux)
    {
        final long cle = (long) (pos.getX() >> 2) << 32 | (pos.getZ() >> 2) & 0xFFFFFFFFL;
        final BlockState deja = peaux.get(cle);
        if (deja != null)
        {
            return deja;
        }
        final Map<BlockState, Integer> votes = new HashMap<>();
        for (int dx = -4; dx <= 4; dx += 2)
        {
            for (int dz = -4; dz <= 4; dz += 2)
            {
                final Terrain.Probe p = Terrain.probe(level, pos.getX() + dx, pos.getZ() + dz);
                if (!p.loaded() || p.water() || p.blocked())
                {
                    continue;
                }
                final BlockState s = level.getBlockState(new BlockPos(pos.getX() + dx, p.ground(), pos.getZ() + dz));
                if (Terrain.natural(s) && s.getFluidState().isEmpty())
                {
                    votes.merge(Terrassier.filtre(s), 1, Integer::sum);
                }
            }
        }
        BlockState choisie = Blocks.GRASS_BLOCK.defaultBlockState();
        int max = 0;
        for (final Map.Entry<BlockState, Integer> v : votes.entrySet())
        {
            if (v.getValue() > max || v.getValue() == max && v.getKey().is(Blocks.GRASS_BLOCK))
            {
                max = v.getValue();
                choisie = v.getKey();
            }
        }
        peaux.put(cle, choisie);
        return choisie;
    }
}
