package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * Registration of the objectives (hill, relic, door) (mod/docs/arenes-gameplay.md): its DeferredRegisters and its hooks into the shared
 * points, called once from {@link ArenaRegistries}. Empty until its task fills it.
 */
public final class ArenaObjectiveParts
{
    private ArenaObjectiveParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
