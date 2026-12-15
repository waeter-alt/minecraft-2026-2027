package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.MarketSites;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The first Entrepôts de la Couronne of a world, set by the server itself the first time it starts: without it there are no
 * stone crates to buy and no imperial road, and no player could get one (the block is for admins). It stands on the
 * ground just outside the spawn protection, east of the spawn, where {@code /commerce empire poser} puts it too.
 * <p>
 * Done once per world: a market an Intendant removes or moves stays as he left it. A world that already has one (set by
 * hand before this existed) gets none more.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ImperialMarketSeed
{
    /** How far east of the first spot the search goes for dry, open ground. */
    private static final int SEARCH = 24;

    private ImperialMarketSeed()
    {
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        // The GameTests lay their structures out around the spawn: a market there would land in one of them
        if (server instanceof GameTestServer)
        {
            return;
        }
        final BlockPos placed = seed(server, () -> spot(server.overworld(), server.getSpawnProtectionRadius()));
        if (placed != null)
        {
            InterregneMod.LOGGER.info("First Entrepôts de la Couronne of this world set at {}", placed.toShortString());
        }
    }

    /**
     * Sets the world's first market at {@code where} unless the world already got one.
     *
     * @return where it was set, null when the world needed none
     */
    @Nullable
    public static BlockPos seed(final MinecraftServer server, final Supplier<BlockPos> where)
    {
        final MarketSites sites = MarketSites.get(server);
        final boolean needed = needsSeed(sites.seeded(), ImperialGate.docks(server, BlockPos.ZERO).size());
        sites.markSeeded();
        if (!needed)
        {
            return null;
        }
        final BlockPos pos = where.get();
        place(server.overworld(), pos);
        return pos;
    }

    /**
     * A world gets its first market once, and only when it has none.
     */
    public static boolean needsSeed(final boolean seeded, final int markets)
    {
        return !seeded && markets == 0;
    }

    /**
     * The ground just outside the spawn protection, east of the spawn: the first column there that is dry, open land
     * (no water, no tree), the very first one when none is.
     */
    public static BlockPos spot(final ServerLevel level, final int protection)
    {
        final BlockPos spawn = level.getSharedSpawnPos();
        // Outside spawn protection: there a non-op player's right-click on the block never reaches it.
        final int x0 = spawn.getX() + protection + 4;
        final int z = spawn.getZ();
        BlockPos first = null;
        for (int dx = 0; dx <= SEARCH; dx++)
        {
            final int x = x0 + dx;
            level.getChunk(x >> 4, z >> 4);
            final BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (first == null)
            {
                first = pos;
            }
            final BlockState ground = level.getBlockState(pos.below());
            if (ground.getFluidState().isEmpty() && !ground.is(BlockTags.LOGS) && !ground.is(BlockTags.LEAVES) && ground.isSolid())
            {
                return pos;
            }
        }
        return first;
    }

    /**
     * Sets an Entrepôts de la Couronne block there and makes it known as a destination.
     */
    public static void place(final ServerLevel level, final BlockPos pos)
    {
        level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        level.setBlock(pos, Crates.MARCHE.get().defaultBlockState(), Block.UPDATE_ALL);
        MarketSites.get(level.getServer()).add(pos.immutable());
    }
}
