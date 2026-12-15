package fr.kodistan.interregne.music;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The music of a mini-game (the archery range...): the game says when it starts and when it ends, the player's client
 * plays the track of the {@code minijeu} pool in a loop meanwhile. The server keeps who is playing what, so a game can
 * ask and a test can check; it never plays anything itself.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class MiniJeuMusique
{
    private static final Map<UUID, String> PLAYING = new HashMap<>();

    private MiniJeuMusique()
    {
    }

    /**
     * Starts the game's track for this player.
     *
     * @param track its name in the {@code minijeu} pool, e.g. {@code stand_de_tir}
     */
    public static void start(final ServerPlayer player, final String track)
    {
        PLAYING.put(player.getUUID(), track);
        send(player, new MiniJeuMusicPayload(true, track));
    }

    /**
     * Stops it (end of the game, whatever the reason). Does nothing if no game music plays for this player.
     */
    public static void stop(final ServerPlayer player)
    {
        if (PLAYING.remove(player.getUUID()) != null)
        {
            send(player, new MiniJeuMusicPayload(false, ""));
        }
    }

    public static boolean playing(final ServerPlayer player)
    {
        return PLAYING.containsKey(player.getUUID());
    }

    private static void send(final ServerPlayer player, final MiniJeuMusicPayload payload)
    {
        if (player.connection != null)
        {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        // The client resets its own side when it leaves: only the server's memory is left to clear
        PLAYING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        PLAYING.clear();
    }
}
