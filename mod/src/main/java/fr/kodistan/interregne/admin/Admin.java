package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Tithe;
import fr.kodistan.interregne.politics.Wars;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Who may use /admin, and how fast. Every payload handler asks {@link #isAdmin} again: the client's word is never taken,
 * and the command's own permission check is only a comfort.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Admin
{
    public static final String REFUS = "Réservé aux opérateurs.";
    /** Actions per second and per player at most: a double click or a forged loop never repeats an action much. */
    public static final int RATE = 8;

    private static final Map<UUID, Deque<Long>> RECENT = new HashMap<>();

    private Admin()
    {
    }

    public static boolean isAdmin(final ServerPlayer player)
    {
        return player != null && player.hasPermissions(2);
    }

    /**
     * Counts one action of this player; false once {@link #RATE} were taken within the last second.
     */
    static boolean takeRate(final UUID player, final long nowMillis)
    {
        final Deque<Long> times = RECENT.computeIfAbsent(player, k -> new ArrayDeque<>());
        while (!times.isEmpty() && nowMillis - times.peekFirst() >= 1000)
        {
            times.pollFirst();
        }
        if (times.size() >= RATE)
        {
            return false;
        }
        times.addLast(nowMillis);
        return true;
    }

    /** For the GameTests, which fire every action in a row. */
    public static void resetRate(final UUID player)
    {
        RECENT.remove(player);
    }

    /** The header of the screen, as seen by this player: a refresh, it never opens the window. */
    public static AdminOpenPayload header(final ServerPlayer player)
    {
        return header(player, false);
    }

    /** The header of the screen; {@code ouvrir} only for {@code /admin}. */
    public static AdminOpenPayload header(final ServerPlayer player, final boolean ouvrir)
    {
        final MinecraftServer server = player.server;
        final Pause.State pause = Pause.state(server);
        final ArenaRotation.Forcing forcing = ArenaState.get(server).forcing();
        final String open = ArenaRuntime.open();
        final Empire empire = Empire.get(server);
        int defaut = 0;
        if (empire.titheActive())
        {
            for (final var colony : Membership.overworldColonies(server))
            {
                if (!Tithe.remaining(server, colony).isEmpty())
                {
                    defaut++;
                }
            }
        }
        final AdminData data = AdminData.get(server);
        return new AdminOpenPayload(pause.paused(), pause.by(), open == null ? "" : open, mode(forcing), AdminSnapshots.warCount(Wars.get(server)),
          server.getPlayerCount(), data.isTesteur(player.getUUID()), data.mayFoundAgain(player.getUUID()), data.citeArrivee() != null,
          empire.titheActive(), defaut, ouvrir, fr.kodistan.interregne.admin.tablette.Estrade.get(server).seatCount(),
          fr.kodistan.interregne.admin.tablette.PublicAssis.active() ? fr.kodistan.interregne.admin.tablette.PublicAssis.seatedCount(server) : -1);
    }

    static byte mode(final ArenaRotation.Forcing forcing)
    {
        return switch (forcing.mode())
        {
            case AUTO -> AdminArenePayload.MODE_AUTO;
            case FORCED -> AdminArenePayload.MODE_FORCEE;
            case CLOSED -> AdminArenePayload.MODE_FERMEE;
        };
    }

    private static boolean subscribed;

    /** MineColonies posts its events on its own bus: subscribed once, at the first server start. */
    @SubscribeEvent
    public static void onServerStarted(final net.neoforged.neoforge.event.server.ServerStartedEvent event)
    {
        if (subscribed)
        {
            return;
        }
        subscribed = true;
        com.minecolonies.api.IMinecoloniesAPI.getInstance().getEventBus().subscribe(
          com.minecolonies.api.eventbus.events.colony.ColonyCreatedModEvent.class, e -> AdminTesteur.onFounded(e.getColony()));
    }

    @SubscribeEvent
    public static void onCommands(final RegisterCommandsEvent event)
    {
        event.getDispatcher().register(Commands.literal("admin").requires(source -> source.hasPermission(2)).executes(context -> {
            final ServerPlayer player = context.getSource().getPlayerOrException();
            if (!isAdmin(player))
            {
                return 0;
            }
            // The tablet is the usual way in; the command still opens the window, as a fallback
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(fr.kodistan.interregne.admin.tablette.Tablette.give(player))
              .withStyle(net.minecraft.ChatFormatting.GOLD), true);
            PacketDistributor.sendToPlayer(player, header(player, true));
            return 1;
        }));
    }
}
