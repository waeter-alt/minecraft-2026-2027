package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.politics.Guerres;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.routes.RouteEnds;
import fr.kodistan.interregne.routes.RouteRegistry;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

/** Wars for the GameTests: one that lasts until the test ends it, or a player's real attack. */
final class GuerreEssai
{
    private GuerreEssai()
    {
    }

    /** A war with no march nor battle: nothing calls it off, the test launches what it needs. */
    static void ouvrir(final MinecraftServer server, final IColony attaquante, final IColony defenseure)
    {
        ouvrir(server, attaquante.getID(), defenseure.getID());
    }

    static void ouvrir(final MinecraftServer server, final int attaquante, final int defenseure)
    {
        Wars.get(server).declare(attaquante, defenseure, server.overworld().getGameTime());
    }

    /** The player's attack, whatever it costs: the refusal, or null. */
    static String attaquer(final ServerPlayer player, final IColony ville, final IColony cible, final int legionnaires, final int archeres)
    {
        return Guerres.attaquer(player, ville, cible, legionnaires, archeres, Long.MAX_VALUE, Long.MAX_VALUE);
    }

    /** A barracks and these level 1 soldiers in it. */
    static void garnison(final ServerLevel level, final IColony ville, final int legionnaires, final int archeres)
    {
        final BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, ville.getCenter().offset(-12, 0, -12));
        final var bloc = com.minecolonies.api.blocks.ModBlocks.blockHutBarracks.defaultBlockState();
        level.setBlock(pos, bloc, Block.UPDATE_ALL);
        bloc.getBlock().setPlacedBy(level, pos, bloc, null, ItemStack.EMPTY);
        final var hut = (com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding) level.getBlockEntity(pos);
        hut.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack(ville.getBuildingManager().getTownHall().getStructurePack()));
        ville.getBuildingManager().addNewBuilding(hut, level);
        ville.getBuildingManager().getBuilding(pos).setBuildingLevel(1);
        for (int i = 0; i < legionnaires + archeres; i++)
        {
            if (!Garrison.welcomeBack(level.getServer(), ville, i < legionnaires ? Garrison.LEGIONNAIRE : Garrison.ARCHERE, 1))
            {
                throw new GameTestAssertException("pas de place pour le soldat " + i);
            }
        }
    }

    /** Takes out of the world what {@link #garnison} and {@link #route} put there: the next test may stand on the same ground. */
    static void nettoyer(final ServerLevel level, final IColony a, final IColony b)
    {
        final RouteRegistry routes = RouteRegistry.get(level.getServer());
        final int route = routes.roadBetween(a.getID(), b.getID());
        if (route >= 0)
        {
            routes.erase(route);
        }
        for (final IColony ville : new IColony[] {a, b})
        {
            ville.getBuildingManager().getBuildings().keySet().stream().toList()
              .forEach(pos -> level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        }
    }

    /** A road from one hall to the other, only in the registry: an attack then has no road to pay nor to lay. */
    static void route(final ServerLevel level, final IColony a, final IColony b)
    {
        final BlockPos p = a.getCenter();
        final int dx = b.getCenter().getX() - p.getX();
        final int dz = b.getCenter().getZ() - p.getZ();
        final int n = Math.abs(dx) + Math.abs(dz) + 1;
        final int[] x = new int[n];
        final int[] y = new int[n];
        final int[] z = new int[n];
        for (int i = 0; i < n; i++)
        {
            x[i] = p.getX() + Integer.signum(dx) * Math.min(i, Math.abs(dx));
            y[i] = p.getY() - 1;
            z[i] = p.getZ() + Integer.signum(dz) * Math.max(0, i - Math.abs(dx));
        }
        RouteRegistry.get(level.getServer()).record(RoutePlan.restore(x, z, y, new byte[n], new boolean[n], new byte[n]),
          new RouteEnds.End(p, null, a.getID(), -1, false), new RouteEnds.End(b.getCenter(), null, b.getID(), -1, false));
    }
}
