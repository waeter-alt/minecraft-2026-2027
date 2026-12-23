package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Remembers which player sent the build request currently being handled on the server thread,
 * since MineColonies drops the player before the work order reaches the work manager.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class BuildContext
{
    private static final ThreadLocal<ServerPlayer> REQUESTER = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> PREPAID = new ThreadLocal<>();

    private BuildContext()
    {
    }

    public static void begin(final ServerPlayer player)
    {
        REQUESTER.set(player);
    }

    /** Orders requested until {@link #end()} were already paid for by the caller (e.g. "Tout reconstruire"). */
    public static void beginPrepaid(final ServerPlayer player)
    {
        REQUESTER.set(player);
        PREPAID.set(true);
    }

    public static void end()
    {
        REQUESTER.remove();
        PREPAID.remove();
    }

    public static boolean prepaid()
    {
        return Boolean.TRUE.equals(PREPAID.get());
    }

    /**
     * A request handled within a tick never outlives it: if its handler threw before {@link #end()}, the next order
     * placed without a player (a citizen's, a scenario's) would be charged to the one who clicked before.
     */
    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (REQUESTER.get() != null || PREPAID.get() != null)
        {
            InterregneMod.LOGGER.warn("Demande de chantier restée ouverte à la fin du tic (exception pendant son traitement ?) : effacée");
            end();
        }
    }

    @Nullable
    public static ServerPlayer requester()
    {
        return REQUESTER.get();
    }
}
