package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server's guard against a double click in a shop window (CIT-03): both packets leave before the window is refreshed, and
 * each was a valid purchase, so two horses were paid for one. The very same action of the same player at the same vendor,
 * within {@link #TICKS} ticks of the last one, is dropped. A player who buys again on purpose clicks after seeing the window
 * refreshed, well past that.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class DoubleAchat
{
    /** Ticks within which the same action counts as the same click (a double click is 2 to 4 ticks apart). */
    public static final int TICKS = 4;

    private record Last(String action, int tick)
    {
    }

    private static final Map<UUID, Last> LAST = new ConcurrentHashMap<>();

    private DoubleAchat()
    {
    }

    /**
     * Whether this action repeats the player's last one within {@link #TICKS} ticks; remembers it either way.
     *
     * @param action what was clicked, the same text for the same action (channel, vendor, action, line, count).
     */
    public static boolean repete(final ServerPlayer player, final String action)
    {
        final int now = player.server.getTickCount();
        final Last before = LAST.put(player.getUUID(), new Last(action, now));
        return before != null && before.action().equals(action) && now - before.tick() <= TICKS;
    }

    /** Forgets the last action of this player (tests that buy again on purpose, logout). */
    public static void oublier(final Player player)
    {
        LAST.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        oublier(event.getEntity());
    }
}
