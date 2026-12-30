package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.ModBuildings;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.routes.plan.HeightField;
import fr.kodistan.interregne.routes.plan.RoutePlan;
import fr.kodistan.interregne.routes.plan.RoutePlanner;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Studies a tunnel under a town, along the line a road already has: the ground is surveyed over a few ticks, the profile
 * worked out on a worker thread, then every block to be dug under the town is looked at, a few cells per tick. Nothing that
 * is not natural ground may be in the way: a cellar, a chest, a mine.
 */
final class TunnelVille
{
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_tunnel_ville", Comparator.comparingLong(ChunkPos::toLong), 20 * 15);
    /** How deep under the lowest ground of the crossing: just enough, then clear of the cellars. */
    private static final int[] PROFONDEURS = {8, 14};
    /** The tunnel is already covered this many cells before the town's land: no portal or cutting touches it. */
    private static final int AVANT = 6;
    private static final int CELLULES_PAR_TICK = 40;
    private static final int MARGE_MINE = 8;

    private final ServerLevel level;
    private final RouteRegistry.Ligne ligne;
    private final int de;
    private final int a;
    private final int route;
    private final TerresRoutes.Terres terres;
    private final Consumer<RoutePlan> fini;
    @Nullable
    private RouteSurvey releve;
    @Nullable
    private HeightField field;
    @Nullable
    private CompletableFuture<RoutePlan> calcul;
    @Nullable
    private RoutePlan plan;
    private int essai;
    private int cellule;

    /**
     * @param de   the cell of the line the tunnel's approach starts from, {@code a} the one it comes back to
     * @param fini called on the server thread with the way down, under and up again, null when there is none
     */
    TunnelVille(final ServerLevel level, final int route, final int de, final int a, final Consumer<RoutePlan> fini)
    {
        this.level = level;
        this.route = route;
        this.ligne = RouteRegistry.get(level.getServer()).ligne(route);
        this.de = de;
        this.a = a;
        this.terres = TerresRoutes.terres(level);
        this.fini = fini;
        final int[] boite = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int i = de; i <= a; i++)
        {
            boite[0] = Math.min(boite[0], ligne.x()[i] - 8);
            boite[1] = Math.min(boite[1], ligne.z()[i] - 8);
            boite[2] = Math.max(boite[2], ligne.x()[i] + 8);
            boite[3] = Math.max(boite[3], ligne.z()[i] + 8);
        }
        this.releve = new RouteSurvey(level, ligne.at(de), ligne.at(a), boite);
    }

    /** @return true once {@code fini} has been called */
    boolean tick()
    {
        if (releve != null)
        {
            if (releve.tick())
            {
                field = releve.field();
                releve = null;
                preparer();
                calculer();
            }
            return false;
        }
        if (calcul != null)
        {
            if (!calcul.isDone())
            {
                return false;
            }
            try
            {
                plan = calcul.join();
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Tunnel planning failed", e);
                plan = null;
            }
            calcul = null;
            cellule = 0;
            if (plan == null || dansUneMine())
            {
                return suivant();
            }
        }
        for (int n = 0; n < CELLULES_PAR_TICK && cellule < plan.length(); n++)
        {
            final Boolean libre = creusable(cellule);
            if (libre == null)
            {
                return false;
            }
            if (!libre)
            {
                return suivant();
            }
            cellule++;
        }
        if (cellule < plan.length())
        {
            return false;
        }
        fini.accept(plan);
        return true;
    }

    void annuler()
    {
        if (releve != null)
        {
            releve.cancel();
        }
    }

    private boolean suivant()
    {
        if (++essai < PROFONDEURS.length)
        {
            calculer();
            return false;
        }
        fini.accept(null);
        return true;
    }

    /** Outside the town the road is the ground one starts from; under it, neither its slabs nor the water count, only the earth. */
    private void preparer()
    {
        final RouteRegistry registry = RouteRegistry.get(level.getServer());
        final HeightField nu = field.crop(field.x0, field.z0, field.x0 + field.w - 1, field.z0 + field.h - 1);
        registry.overlay(field);
        for (int i = 0; i < field.flags.length; i++)
        {
            if (terres.de(field.x0 + i % field.w, field.z0 + i / field.w) != 0)
            {
                field.ground[i] = nu.bed[i];
                field.bed[i] = nu.bed[i];
                field.flags[i] = (byte) (nu.flags[i] & (HeightField.UNKNOWN | HeightField.LAVA | HeightField.BLOCKED));
            }
        }
    }

    private void calculer()
    {
        final int n = a - de + 1;
        final int[] x = java.util.Arrays.copyOfRange(ligne.x(), de, a + 1);
        final int[] z = java.util.Arrays.copyOfRange(ligne.z(), de, a + 1);
        final boolean[] sous = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            for (int k = Math.max(0, i - AVANT); k <= Math.min(n - 1, i + AVANT) && !sous[i]; k++)
            {
                sous[i] = terres.de(x[k], z[k]) != 0;
            }
        }
        final int startY = ligne.y()[de];
        final int endY = ligne.y()[a];
        final int profondeur = PROFONDEURS[essai];
        final HeightField on = field;
        calcul = CompletableFuture.supplyAsync(() -> RoutePlanner.tunnel(on, x, z, sous, profondeur, startY, endY), Util.backgroundExecutor());
    }

    /** Whether the town may dig its mine where the tunnel would pass. */
    private boolean dansUneMine()
    {
        for (int i = 0; i < plan.length(); i++)
        {
            final int ville = terres.de(plan.x[i], plan.z[i]);
            final IColony colony = ville == 0 || i > 0 && ville == terres.de(plan.x[i - 1], plan.z[i - 1]) ? null
                                     : IColonyManager.getInstance().getColonyByWorld(ville, level);
            if (colony == null)
            {
                continue;
            }
            for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
            {
                if (building.getBuildingType() != ModBuildings.miner.get())
                {
                    continue;
                }
                final int[] box = RouteEnds.box(building.getCorners());
                for (int k = 0; k < plan.length(); k++)
                {
                    if (plan.x[k] >= box[0] - MARGE_MINE && plan.x[k] <= box[2] + MARGE_MINE && plan.z[k] >= box[1] - MARGE_MINE && plan.z[k] <= box[3] + MARGE_MINE)
                    {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether all this cell digs or lines under a town is natural ground; null while its chunks are not there. */
    @Nullable
    private Boolean creusable(final int i)
    {
        if (terres.de(plan.x[i], plan.z[i]) == 0)
        {
            return true;
        }
        boolean la = true;
        for (final int dx : new int[] {-4, 4})
        {
            for (final int dz : new int[] {-4, 4})
            {
                final ChunkPos chunk = new ChunkPos(plan.x[i] + dx >> 4, plan.z[i] + dz >> 4);
                if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null)
                {
                    level.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk);
                    la = false;
                }
            }
        }
        if (!la)
        {
            return null;
        }
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dz = -4; dz <= 4; dz++)
        {
            for (int dx = -4; dx <= 4; dx++)
            {
                for (int y = plan.y[i] - 1; dx * dx + dz * dz <= RouteBuilder.RING_1 && y <= plan.y[i] + 6; y++)
                {
                    final BlockState state = level.getBlockState(pos.set(plan.x[i] + dx, y, plan.z[i] + dz));
                    if (!state.isAir() && state.getFluidState().isEmpty() && !Terrain.natural(state) && !Terrain.clearable(level, pos, state)
                          && !RouteRegistry.get(level.getServer()).roadBlock(pos, state))
                    {
                        InterregneMod.LOGGER.info("Route {} : pas de tunnel à {} de fond, {} en {}", route, PROFONDEURS[essai], state.getBlock(), pos.toShortString());
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
