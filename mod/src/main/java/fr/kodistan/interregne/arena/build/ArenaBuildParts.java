package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.arena.ArenaSessions;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** The lent builds' hooks and listeners, registered once through {@code ArenaRegistries}. */
public final class ArenaBuildParts
{
    private ArenaBuildParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaSessions.addExitHook(ArenaBuildLoan::clear);
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaBuildLoan.reset());
    }
}
