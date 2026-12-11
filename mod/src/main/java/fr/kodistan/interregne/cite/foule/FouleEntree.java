package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.editeur.PnjPositions;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.network.Net;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sends the crowd to a player who enters the city or logs in inside it. Its own subscriber: it reads the city zone the
 * music uses ({@link CityZone}) without touching the music's tracker, together with the ways' own bounds. Under the
 * measuring switch nothing is sent: the old crowd of entities is back instead.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class FouleEntree
{
    private static final int PERIODE = 20;
    private static final int MARGE = 16;

    private static final Map<UUID, Boolean> DEDANS = new HashMap<>();
    private static int envoi;

    private FouleEntree()
    {
    }

    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % PERIODE != 0 || FouleMode.entites())
        {
            return;
        }
        final CiteFoule foule = CiteFoule.get(player.server);
        if (foule.vide())
        {
            return;
        }
        final boolean avant = DEDANS.getOrDefault(player.getUUID(), false);
        final boolean dedans = dedans(player, foule, avant);
        DEDANS.put(player.getUUID(), dedans);
        if (dedans && !avant)
        {
            envoyer(player);
        }
    }

    static boolean dedans(final ServerPlayer player, final CiteFoule foule, final boolean avant)
    {
        final String dim = player.level().dimension().location().toString();
        if (!dim.equals(foule.dimension()))
        {
            return false;
        }
        return dedans(dim, player.getX(), player.getZ(), Empire.get(player.server).cityZone(), foule.bornes(), avant);
    }

    /**
     * Inside the music's zone or inside the ways' bounds plus {@link #MARGE}: the zone only adds, so the crowd still
     * arrives as early at the south gate and still reaches a player on a way that runs past the zone.
     */
    static boolean dedans(final String dim, final double x, final double z, @Nullable final CityZone zone, final int[] b, final boolean avant)
    {
        if (zone != null && zone.contains(dim, x, z, avant))
        {
            return true;
        }
        final int marge = MARGE + (avant ? CityZone.HYSTERESIS : 0);
        return x >= b[0] - marge && x <= b[2] + 1 + marge && z >= b[1] - marge && z <= b[3] + 1 + marge;
    }

    /** Sends the crowd as it is now (ways and zones of the moment) to this player. */
    public static void envoyer(final ServerPlayer player)
    {
        if (FouleMode.entites())
        {
            return;
        }
        final CiteFoule foule = CiteFoule.get(player.server);
        final FoulePayload.Donnees donnees = foule.vide() ? FoulePayload.Donnees.VIDES : new FoulePayload.Donnees(foule.graphe(), foule.zones(player.server));
        for (final FoulePayload p : FoulePayload.decouper(++envoi, donnees))
        {
            PacketDistributor.sendToPlayer(player, p);
        }
    }

    /** Sends the crowd again to everybody inside the city (the ways were drawn anew, or the zones moved). */
    public static void renvoyer(final net.minecraft.server.MinecraftServer server)
    {
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (DEDANS.getOrDefault(player.getUUID(), false))
            {
                envoyer(player);
            }
        }
    }

    /**
     * The NPC editor moved, turned back or reset a vendor: its safety zone goes with it, so everybody inside the city gets
     * the zones of the moment (the ways they already have stay).
     */
    @SubscribeEvent
    public static void onPnjChanged(final PnjPositions.Changed event)
    {
        final net.minecraft.server.MinecraftServer server = event.level().getServer();
        if (FouleMode.entites())
        {
            return;
        }
        final CiteFoule foule = CiteFoule.get(server);
        if (foule.vide())
        {
            return;
        }
        final FouleZonesPayload payload = FouleZonesPayload.de(foule.zones(server));
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            if (DEDANS.getOrDefault(player.getUUID(), false))
            {
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        DEDANS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onChangeDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        DEDANS.remove(event.getEntity().getUUID());
    }

    /** The crowd's payload, registered here so the crowd keeps its pieces in its own package. */
    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Reseau
    {
        private Reseau()
        {
        }

        @SubscribeEvent
        public static void onRegister(final RegisterPayloadHandlersEvent event)
        {
            Net.toClient(event.registrar("1"), FoulePayload.TYPE, FoulePayload.STREAM_CODEC, p -> FouleReception.recevoir(p));
            Net.toClient(event.registrar("1"), FouleZonesPayload.TYPE, FouleZonesPayload.STREAM_CODEC, p -> FouleReception.recevoirZones(p.zones()));
        }
    }
}
