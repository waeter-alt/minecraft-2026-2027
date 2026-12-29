package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.core.blocks.decorative.BlockConstructionTape;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.util.ChunkDataHelper;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteMemoire;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.TerresRoutes;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A country of its own for the tests of roads between real towns: a plain far from the tests' plots, whose size, thickness
 * and trees each test chooses, with towns of a few chunks on it. Coordinates are relative to its corner, y to its grass.
 */
final class BancRoutes
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    /** The grass. */
    static final int SOL = 100;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    final GameTestHelper helper;
    final ServerLevel level;
    final int x0;
    final int z0;
    final int w;
    final int h;
    final int epaisseur;
    final List<IColony> villes = new ArrayList<>();
    final List<ServerPlayer> joueurs = new ArrayList<>();
    private final int premiereRoute;

    /** A plain w by h blocks (whole chunks), {@code epaisseur} thick; nothing around it. */
    BancRoutes(final GameTestHelper helper, final int w, final int h, final int epaisseur)
    {
        this.helper = helper;
        this.level = helper.getLevel();
        this.w = w;
        this.h = h;
        this.epaisseur = epaisseur;
        this.x0 = 20_000 + 2_048 * NEXT.incrementAndGet();
        this.z0 = 20_000;
        this.premiereRoute = RouteRegistry.get(level.getServer()).roadCount();
        forcer(true);
        for (int x = 0; x < w; x++)
        {
            for (int z = 0; z < h; z++)
            {
                for (int y = -epaisseur + 1; y <= 0; y++)
                {
                    level.setBlock(at(x, y, z), (y == 0 ? Blocks.GRASS_BLOCK : y > -4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), FLAGS);
                }
            }
        }
    }

    private void forcer(final boolean garder)
    {
        for (int cx = x0 - 16 >> 4; cx <= x0 + w + 15 >> 4; cx++)
        {
            for (int cz = z0 - 16 >> 4; cz <= z0 + h + 15 >> 4; cz++)
            {
                level.setChunkForced(cx, cz, garder);
            }
        }
    }

    BlockPos at(final int x, final int y, final int z)
    {
        return new BlockPos(x0 + x, SOL + y, z0 + z);
    }

    ServerPlayer joueur(final String nom, final int x, final int z)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom + NEXT.incrementAndGet()));
        joueurs.add(player);
        placer(player, x, z);
        return player;
    }

    void placer(final ServerPlayer player, final int x, final int z)
    {
        player.teleportTo(level, x0 + x + 0.5, SOL + 1, z0 + z + 0.5, 0, 0);
    }

    /** A real town whose land is the {@code rayon} chunks around the one its town hall stands in, and nothing else. */
    IColony ville(final String nom, final int x, final int z, final int rayon)
    {
        final ServerPlayer owner = joueur("br_", x, z);
        // helper.relativePos turns the position about the plot twice: far from it, the town went elsewhere
        final IColony ville = AdminTests.town(helper, owner, nom + " " + NEXT.incrementAndGet(), at(x, 1, z).subtract(helper.absolutePos(BlockPos.ZERO)));
        helper.assertTrue(ville.getCenter().equals(at(x, 1, z)), "la ville est en " + ville.getCenter().toShortString());
        villes.add(ville);
        terres(ville, rayon);
        return ville;
    }

    /** The town's land becomes the {@code rayon} chunks around its centre. */
    void terres(final IColony ville, final int rayon)
    {
        terres(level, ville, rayon);
    }

    static void terres(final ServerLevel level, final IColony ville, final int rayon)
    {
        ChunkDataHelper.staticClaimInRange((Colony) ville, false, ville.getCenter(), 14, level, true);
        ChunkDataHelper.staticClaimInRange((Colony) ville, true, ville.getCenter(), rayon, level, true);
    }

    /** A square wall this far from the town hall each way, recorded without its blocks, with a gate in the middle of each side. */
    void muraille(final IColony ville, final int demi)
    {
        final int x = ville.getCenter().getX();
        final int z = ville.getCenter().getZ();
        WallRegistry.get(level.getServer()).put(ville, new WallRegistry.Wall(
          List.of(new WallTrace.Point(x - demi, z - demi), new WallTrace.Point(x + demi, z - demi), new WallTrace.Point(x + demi, z + demi),
            new WallTrace.Point(x - demi, z + demi)),
          List.of(new WallTrace.Point(x, z - demi), new WallTrace.Point(x + demi, z), new WallTrace.Point(x, z + demi), new WallTrace.Point(x - demi, z)),
          true, 1, new HashMap<>(), new long[0], 0));
    }

    int ville(final BlockPos pos)
    {
        return TerresRoutes.terres(level).de(pos.getX(), pos.getZ());
    }

    /** Every block of the country, from {@code bas} under the grass to 30 above it, air left out. */
    Map<Long, BlockState> releve(final int bas)
    {
        final Map<Long, BlockState> out = new HashMap<>();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -8; x < w + 8; x++)
        {
            for (int z = -8; z < h + 8; z++)
            {
                for (int y = -bas; y <= 30; y++)
                {
                    final BlockState state = level.getBlockState(pos.set(x0 + x, SOL + y, z0 + z));
                    // The builders' tape round a new town hall comes by itself, a while after the founding
                    if (!state.isAir() && !(state.getBlock() instanceof BlockConstructionTape))
                    {
                        out.put(pos.asLong(), state);
                    }
                }
            }
        }
        return out;
    }

    /** The positions whose block is not what it was. */
    static List<BlockPos> ecarts(final Map<Long, BlockState> avant, final Map<Long, BlockState> apres)
    {
        final List<BlockPos> out = new ArrayList<>();
        avant.forEach((pos, state) -> {
            if (apres.get(pos) != state)
            {
                out.add(BlockPos.of(pos));
            }
        });
        apres.keySet().stream().filter(pos -> !avant.containsKey(pos)).forEach(pos -> out.add(BlockPos.of(pos)));
        return out;
    }

    /** The last road recorded since this country was made, -1 when there is none. */
    int route()
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        for (int i = registry.roadCount() - 1; i >= premiereRoute; i--)
        {
            if (registry.standing(i))
            {
                return i;
            }
        }
        return -1;
    }

    /** Takes the towns, the roads, the players and the ground out again. */
    void fermer()
    {
        RoutesEnCours.abandonner(level.getServer());
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        for (int i = premiereRoute; i < registry.roadCount(); i++)
        {
            registry.erase(i);
        }
        RouteMemoire.get(level.getServer()).vider();
        for (final IColony ville : villes)
        {
            WallRegistry.get(level.getServer()).remove(ville);
            Wars.get(level.getServer()).removeColony(ville.getID());
            fr.kodistan.interregne.tutorial.RivaleData.get(level.getServer()).oublier(ville.getID());
            if (IColonyManager.getInstance().getColonyByWorld(ville.getID(), level) == ville)
            {
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
        }
        joueurs.forEach(ArenaSessionTests::leave);
        level.getEntities((Entity) null, new AABB(x0 - 16, SOL - 60, z0 - 16, x0 + w + 16, SOL + 60, z0 + h + 16)).stream()
          .filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
        forcer(false);
    }

    /** Runs a step of a test, closing the country when it fails. */
    void etape(final Runnable corps)
    {
        try
        {
            corps.run();
        }
        catch (final RuntimeException e)
        {
            fermer();
            throw e;
        }
    }
}
