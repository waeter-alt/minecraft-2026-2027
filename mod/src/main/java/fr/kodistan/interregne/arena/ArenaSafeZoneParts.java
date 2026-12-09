package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * Registration of the safe zones (spawn balconies), launchpads and drops (mod/docs/arenes-gameplay.md): its DeferredRegisters and its hooks into the shared
 * points, called once from {@link ArenaRegistries}. Empty until its task fills it.
 */
public final class ArenaSafeZoneParts
{
    private ArenaSafeZoneParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
