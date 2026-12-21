package fr.kodistan.interregne.music;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.region.RegionData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What each client's music needs to know and cannot find out alone: where the imperial city is, and whether the player
 * stands in a colony's zone. Music is played locally, so the server only tells; it never plays anything.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MusicSync
{
    private static final int CHECK_INTERVAL = 20;

    /**
     * The colony each player was last told about ({@link RegionData#key}), nothing outside.
     */
    private static final Map<UUID, String> TOLD = new HashMap<>();
    /**
     * The dungeon (1 to 3) each player was last told about, nothing for none.
     */
    private static final Map<UUID, Integer> TOLD_DUNGEON = new HashMap<>();

    private MusicSync()
    {
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (event.getServer().getTickCount() % CHECK_INTERVAL != 0)
        {
            return;
        }
        final List<String> destinations = new ArrayList<>();
        for (final String id : List.of("donjon_1", "donjon_2", "donjon_3"))
        {
            final PortalDefs.Def def = PortalDefs.byId(id);
            final PortalConfig.Destination d = def == null ? null : PortalConfig.destination(def);
            destinations.add(d == null ? "" : d.dimension().toString());
        }
        for (final ServerPlayer player : event.getServer().getPlayerList().getPlayers())
        {
            final int dungeon = DonjonMusique.numero(player.level().dimension().location().toString(), destinations);
            if (dungeon != TOLD_DUNGEON.getOrDefault(player.getUUID(), 0))
            {
                TOLD_DUNGEON.put(player.getUUID(), dungeon);
                PacketDistributor.sendToPlayer(player, new DonjonPresencePayload(dungeon));
            }
            final IColony colony = colonyAt(player.serverLevel(), player.blockPosition());
            final String key = colony == null ? "" : RegionData.key(colony);
            if (!key.equals(TOLD.getOrDefault(player.getUUID(), "")))
            {
                TOLD.put(player.getUUID(), key);
                PacketDistributor.sendToPlayer(player, new ColonyPresencePayload(colony != null, colony == null ? "" : colony.getName()));
            }
        }
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof final ServerPlayer player)
        {
            // The client starts from "no colony": forget what it was told on a previous visit
            TOLD.remove(player.getUUID());
            TOLD_DUNGEON.remove(player.getUUID());
            PacketDistributor.sendToPlayer(player, CityZonePayload.of(Empire.get(player.server).cityZone()));
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        TOLD.remove(event.getEntity().getUUID());
        TOLD_DUNGEON.remove(event.getEntity().getUUID());
    }

    /**
     * Sets (or, with null, removes) the imperial city's zone and tells every player.
     */
    public static void setCityZone(final MinecraftServer server, @Nullable final CityZone zone)
    {
        Empire.get(server).setCityZone(zone);
        PacketDistributor.sendToAllPlayers(CityZonePayload.of(zone));
    }

    @Nullable
    private static IColony colonyAt(final ServerLevel level, final BlockPos pos)
    {
        return IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
    }
}
