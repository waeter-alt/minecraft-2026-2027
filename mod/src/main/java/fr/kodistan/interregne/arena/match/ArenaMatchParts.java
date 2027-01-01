package fr.kodistan.interregne.arena.match;

import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import net.neoforged.bus.api.IEventBus;

/** The match screen's server side hooks, registered once through {@code ArenaRegistries}. */
public final class ArenaMatchParts
{
    private ArenaMatchParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaEvents.addStateProvider(ArenaMatchInfo::fill);
    }
}
