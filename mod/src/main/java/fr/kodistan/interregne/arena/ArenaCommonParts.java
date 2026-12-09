package fr.kodistan.interregne.arena;

import net.neoforged.bus.api.IEventBus;

/**
 * Registration of the common items: arena equipment, bounty, series rewards, life shards, hit marker, Frenzy (mod/docs/arenes-gameplay.md): its DeferredRegisters and its hooks into the shared
 * points, called once from {@link ArenaRegistries}. Empty until its task fills it.
 */
public final class ArenaCommonParts
{
    private ArenaCommonParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
