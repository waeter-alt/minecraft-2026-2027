package fr.kodistan.interregne.routes;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.tutorial.Rivale;
import fr.kodistan.interregne.walls.WallRegistry;
import fr.kodistan.interregne.walls.WallTrace;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The war road to the tutorial's rival goes once the war is over: when everyone who fought there is back in the town,
 * it is taken out and the ground is as it was. Until then an arrow leads them home. The road of a war between players stays.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RouteTuto extends SavedData
{
    private static final String NAME = "interregne_route_tuto";
    private static final int EVERY = 20;
    /** Back home: this close to a gate of the wall, or to the town hall of a town without one. */
    private static final int PRES_PORTE = 12;
    private static final int PRES_HOTEL = 40;
    /** Ticks on the town's land without coming in after which he no longer needs the road. */
    private static final int PATIENCE = 5 * 60 * 20;

    private static final class Suivi
    {
        private final int memoire;
        private final int ville;
        private final int rivale;
        private final BlockPos centre;
        /** The road's number, -1 as long as it is being built. */
        private int route = -1;
        /** Members of the town who came before the rival. */
        private final Set<UUID> combattants = new HashSet<>();
        /** For how many ticks each of them has been on the town's land; starts again with the server. */
        private final Map<UUID, Integer> surSesTerres = new HashMap<>();

        private Suivi(final int memoire, final int ville, final int rivale, final BlockPos centre)
        {
            this.memoire = memoire;
            this.ville = ville;
            this.rivale = rivale;
            this.centre = centre;
        }
    }

    private final List<Suivi> suivis = new ArrayList<>();

    public static RouteTuto get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(RouteTuto::new, RouteTuto::load, null), NAME);
    }

    /** The site of a war road starts: noted when it is the tutorial's, so its ground comes back even if the site is lost. */
    void ouvrir(final MinecraftServer server, final int memoire, final IColony a, final IColony b)
    {
        final IColony ville = Rivale.estRivaleDe(server, a.getID(), b.getID()) ? a : Rivale.estRivaleDe(server, b.getID(), a.getID()) ? b : null;
        if (ville != null)
        {
            final IColony rivale = ville == a ? b : a;
            suivis.add(new Suivi(memoire, ville.getID(), rivale.getID(), rivale.getCenter()));
            setDirty();
        }
    }

    void batie(final int memoire, final int route)
    {
        suivis.stream().filter(suivi -> suivi.memoire == memoire).forEach(suivi -> suivi.route = route);
        setDirty();
    }

    /** Whether this number is a war road's of the tutorial, built or not. */
    boolean suit(final int memoire)
    {
        return suivis.stream().anyMatch(suivi -> suivi.memoire == memoire);
    }

    void oublier(final int memoire)
    {
        if (suivis.removeIf(suivi -> suivi.memoire == memoire))
        {
            setDirty();
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (server.getTickCount() % EVERY == 0 && server.overworld() != null && !fr.kodistan.interregne.admin.Pause.active())
        {
            get(server).passer(server.overworld());
        }
    }

    private void passer(final ServerLevel level)
    {
        final MinecraftServer server = level.getServer();
        for (final Suivi suivi : List.copyOf(suivis))
        {
            final IColony ville = IColonyManager.getInstance().getColonyByWorld(suivi.ville, level);
            // From the site on: gone before the road was finished, he had no arrow home and the road went under his feet (cv9c)
            if (ville != null)
            {
                compter(level, suivi, ville);
            }
            if (suivi.route < 0)
            {
                if (!WarRoad.building(suivi.ville, suivi.rivale))
                {
                    // Lost with a crash: only what it had laid is left
                    RouteMemoire.get(server).effacer(suivi.memoire, null, new long[0]);
                    oublier(suivi.memoire);
                }
                continue;
            }
            if (!RouteRegistry.get(server).standing(suivi.route))
            {
                suivi.combattants.stream().map(server.getPlayerList()::getPlayer).filter(java.util.Objects::nonNull)
                  .forEach(player -> PacketDistributor.sendToPlayer(player, new RetourRoutePayload(false)));
                oublier(suivi.memoire);
                continue;
            }
            if (enGuerre(level, suivi, ville) || TerresVeille.coud(suivi.route))
            {
                continue;
            }
            boolean rentres = true;
            for (final UUID id : suivi.combattants)
            {
                final ServerPlayer player = ville == null ? null : server.getPlayerList().getPlayer(id);
                if (player != null && ville.getPermissions().isColonyMember(player))
                {
                    final boolean chezLui = player.isAlive() && player.serverLevel() == level && rentre(level, suivi, ville, player);
                    PacketDistributor.sendToPlayer(player, new RetourRoutePayload(!chezLui));
                    rentres &= chezLui;
                }
            }
            if (rentres)
            {
                TerresVeille.effacer(level, suivi.route);
                oublier(suivi.memoire);
                InterregneMod.LOGGER.info("Route de guerre du tuto {} : effacée, les combattants de la ville {} sont rentrés", suivi.route, suivi.ville);
            }
        }
    }

    private static boolean rentre(final ServerLevel level, final Suivi suivi, final IColony ville, final ServerPlayer player)
    {
        final int x = player.getBlockX();
        final int z = player.getBlockZ();
        if (TerresRoutes.terres(level).de(x, z) != suivi.ville)
        {
            suivi.surSesTerres.remove(player.getUUID());
        }
        else if (suivi.surSesTerres.merge(player.getUUID(), EVERY, Integer::sum) > PATIENCE)
        {
            return true;
        }
        final WallRegistry.Wall mur = WallRegistry.get(level.getServer()).of(ville);
        final boolean close = mur != null && mur.closed() && mur.level() >= 1;
        return rentre(close ? mur.points() : List.of(), close ? mur.gates() : List.of(), ville.getCenter(), x, z);
    }

    /** @param mur the corners of the town's closed wall, empty without one */
    static boolean rentre(final List<WallTrace.Point> mur, final List<WallTrace.Point> portes, final BlockPos hotel, final int x, final int z)
    {
        return mur.isEmpty() ? Math.hypot(x - hotel.getX(), z - hotel.getZ()) <= PRES_HOTEL
                 : RouteEnds.inside(mur, x, z) || portes.stream().anyMatch(porte -> Math.hypot(x - porte.x(), z - porte.z()) <= PRES_PORTE);
    }

    /** Tests: whoever stands on this town's land has been there for as long as it takes. */
    public void debugPatienceEcoulee(final int ville)
    {
        suivis.stream().filter(suivi -> suivi.ville == ville).forEach(suivi -> suivi.surSesTerres.replaceAll((id, ticks) -> PATIENCE));
    }

    private void compter(final ServerLevel level, final Suivi suivi, final IColony ville)
    {
        for (final ServerPlayer player : level.players())
        {
            if (!player.isSpectator() && Math.hypot(player.getX() - suivi.centre.getX(), player.getZ() - suivi.centre.getZ()) <= Rivale.DEVANT
                  && ville.getPermissions().isColonyMember(player) && suivi.combattants.add(player.getUUID()))
            {
                setDirty();
            }
        }
    }

    private static boolean enGuerre(final ServerLevel level, final Suivi suivi, @Nullable final IColony ville)
    {
        final IColony rivale = IColonyManager.getInstance().getColonyByWorld(suivi.rivale, level);
        // Towns' numbers are given again: another town may have the rival's by now
        if (ville == null || rivale == null || !rivale.getCenter().equals(suivi.centre))
        {
            return false;
        }
        return Wars.get(level.getServer()).between(suivi.ville, suivi.rivale) || WarMarches.marching(suivi.ville, suivi.rivale)
                 || WarMarches.marching(suivi.rivale, suivi.ville) || WarAssaults.hasAssault(rivale) || WarAssaults.hasAssault(ville);
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag list = new ListTag();
        for (final Suivi suivi : suivis)
        {
            final CompoundTag entry = new CompoundTag();
            entry.putInt("memoire", suivi.memoire);
            entry.putInt("ville", suivi.ville);
            entry.putInt("rivale", suivi.rivale);
            entry.putLong("centre", suivi.centre.asLong());
            entry.putInt("route", suivi.route);
            final ListTag ids = new ListTag();
            for (final UUID id : suivi.combattants)
            {
                ids.add(net.minecraft.nbt.NbtUtils.createUUID(id));
            }
            entry.put("combattants", ids);
            list.add(entry);
        }
        tag.put("suivis", list);
        return tag;
    }

    public static RouteTuto load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final RouteTuto out = new RouteTuto();
        for (final Tag one : tag.getList("suivis", Tag.TAG_COMPOUND))
        {
            final CompoundTag entry = (CompoundTag) one;
            final Suivi suivi = new Suivi(entry.getInt("memoire"), entry.getInt("ville"), entry.getInt("rivale"), BlockPos.of(entry.getLong("centre")));
            suivi.route = entry.getInt("route");
            for (final Tag id : entry.getList("combattants", Tag.TAG_INT_ARRAY))
            {
                suivi.combattants.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
            }
            out.suivis.add(suivi);
        }
        return out;
    }
}
