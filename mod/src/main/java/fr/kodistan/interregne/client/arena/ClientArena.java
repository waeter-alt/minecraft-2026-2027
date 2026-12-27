package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import fr.kodistan.interregne.network.ArenaStillDeadPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the client knows of the arena: which one it is in, every arena player's colony, its own death state and its PvP
 * HUD state. Stored here only; the HUD, the music and the announcer read it.
 */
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

    /** The arena entered, null out of the arenas. */
    @Nullable
    private static ArenaEnterPayload arena;
    /** When the arena was entered (System.currentTimeMillis), for the name shown in big. */
    private static long enteredAtMillis;
    private static ArenaStatePayload state = ArenaStatePayload.EMPTY;

    /** The death under way, null when alive; when it was received, and when the server was last asked about it. */
    @Nullable
    private static ArenaDeathPayload dead;
    private static long deadSinceMillis;
    private static int chosenSpawn = -1;
    private static long askedAtMillis;
    private static final long ASK_AFTER_MS = 2500;

    /** The client's game time when the state arrived: its durations count down from there. */
    private static long stateGameTime;

    private ClientArena()
    {
    }

    public static void setCamps(final Map<UUID, Integer> received)
    {
        camps = Map.copyOf(received);
        // The server sends no camps when the player leaves the arena: the events of the arena go with them
        if (camps.isEmpty())
        {
            leave();
        }
    }

    private static boolean incognito;

    private static void leave()
    {
        events.clear();
        arena = null;
        incognito = false;
        state = ArenaStatePayload.EMPTY;
    }

    /** In an arena: from the entry until the server says the player left (empty camps), or the logout. */
    public static boolean inArena()
    {
        return arena != null;
    }

    @Nullable
    public static ArenaEnterPayload arena()
    {
        return arena;
    }

    public static long enteredAtMillis()
    {
        return enteredAtMillis;
    }

    public static void onEnter(final ArenaEnterPayload payload)
    {
        arena = payload;
        enteredAtMillis = System.currentTimeMillis();
        state = ArenaStatePayload.EMPTY;
        events.clear();
    }

    /** An admin in the arena without the others seeing him. */
    public static boolean incognito()
    {
        return incognito;
    }

    public static void onIncognito(final boolean hidden)
    {
        incognito = hidden;
    }

    public static void onState(final ArenaStatePayload payload)
    {
        state = payload;
        stateGameTime = gameTime();
    }

    public static ArenaStatePayload state()
    {
        return state;
    }

    /** What is left now of a duration the last state carried (bonus, bat), never below 0. */
    public static int ticksLeft(final int ticksWhenSent)
    {
        return (int) Math.max(0, ticksWhenSent - Math.max(0, gameTime() - stateGameTime));
    }

    private static long gameTime()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    /** Fake data for the UiShot captures: as if the player had entered this arena and received this state. */
    public static void demo(final ArenaEnterPayload entered, final ArenaStatePayload demoState, final long enteredMillisAgo)
    {
        onEnter(entered);
        enteredAtMillis = System.currentTimeMillis() - enteredMillisAgo;
        onState(demoState);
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
            dead = payload;
            chosenSpawn = payload.chosen();
            deadSinceMillis = Util.getMillis();
            askedAtMillis = 0;
            ArenaDeathCamera.start(payload.death());
            minecraft.setScreen(new ArenaRespawnScreen(payload, false));
        }
        else
        {
            dead = null;
            ArenaDeathCamera.stop();
            // The kit menu too: it goes back to the respawn screen when closed, which nothing would close any more
            if (minecraft.screen instanceof ArenaRespawnScreen
                  || minecraft.screen instanceof ArenaKitScreen kits && kits.context() == ArenaKitsPayload.Context.RESPAWN)
            {
                minecraft.setScreen(null);
            }
        }
    }

    /** The spawn point picked on the respawn screen, so that the screen opened again after Escape shows it, not the preselected one. */
    static void chose(final int spawn)
    {
        chosenSpawn = spawn;
    }

    /** Dead in the arena, as far as the server said. */
    public static boolean isDead()
    {
        return dead != null;
    }

    /**
     * A dead player always has their respawn screen (the pause menu, opened over it by Escape, gives it back when
     * closed), and a countdown long over asks the server for its word instead of waiting forever.
     */
    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (dead == null || minecraft.player == null)
        {
            return;
        }
        final long now = Util.getMillis();
        if (minecraft.screen == null)
        {
            minecraft.setScreen(new ArenaRespawnScreen(dead, (int) Math.max(0, dead.ticks() * 50L - (now - deadSinceMillis)), chosenSpawn));
        }
        if (now - deadSinceMillis > dead.ticks() * 50L + ASK_AFTER_MS && now - askedAtMillis > ASK_AFTER_MS && !minecraft.isPaused())
        {
            askedAtMillis = now;
            PacketDistributor.sendToServer(new ArenaStillDeadPayload());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        camps = Map.of();
        leave();
        dead = null;
        ArenaDeathCamera.stop();
    }
}
