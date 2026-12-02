package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What the client knows of the arena: every arena player's colony, and its own death state. */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientArena
{
    private static Map<UUID, Integer> camps = Map.of();

    private static final int KEPT_EVENTS = 16;
    private static final Deque<Received> events = new ArrayDeque<>();

    /** An arena event with the moment this client received it (System.currentTimeMillis), for the timing of the HUD. */
    public record Received(ArenaEventPayload event, long atMillis)
    {
    }

    private ClientArena()
    {
    }

    public static void setCamps(final Map<UUID, Integer> received)
    {
        camps = Map.copyOf(received);
        // The server sends no camps when the player leaves the arena: the events of the arena go with them
        if (camps.isEmpty())
        {
            events.clear();
        }
    }

    /** A living player of one's own arena colony: outlined in the colony's color, through walls. */
    public static boolean glows(final Entity entity)
    {
        if (camps.isEmpty() || !(entity instanceof Player other))
        {
            return false;
        }
        final Player self = Minecraft.getInstance().player;
        if (self == null)
        {
            return false;
        }
        final PlayerTeam team = other.getTeam();
        return ArenaCamps.outlined(camps, self.getUUID(), other.getUUID(), team == null ? null : team.getName());
    }

    /** What happened in the arena, kept for the PvP HUD (kill feed, announcements): the last few, oldest first. */
    public static void onEvent(final ArenaEventPayload event)
    {
        events.addLast(new Received(event, System.currentTimeMillis()));
        while (events.size() > KEPT_EVENTS)
        {
            events.removeFirst();
        }
    }

    public static List<Received> events()
    {
        return List.copyOf(events);
    }

    public static void onDeathState(final ArenaDeathPayload payload)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (payload.dead())
        {
            ArenaDeathCamera.start(payload.death());
            minecraft.setScreen(new ArenaRespawnScreen(payload, false));
        }
        else
        {
            ArenaDeathCamera.stop();
            if (minecraft.screen instanceof ArenaRespawnScreen)
            {
                minecraft.setScreen(null);
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        camps = Map.of();
        events.clear();
        ArenaDeathCamera.stop();
    }
}
