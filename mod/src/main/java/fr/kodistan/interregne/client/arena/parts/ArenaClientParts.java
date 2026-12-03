package fr.kodistan.interregne.client.arena.parts;

import net.neoforged.bus.api.IEventBus;

/**
 * Client side of {@code arena.ArenaRegistries}: each feature's renderers and client listeners, one class per feature.
 * Called from the mod constructor on a client only.
 */
public final class ArenaClientParts
{
    private ArenaClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        KitClientParts.register(modBus);
        PickupClientParts.register(modBus);
        BatClientParts.register(modBus);
        ReinforcementClientParts.register(modBus);
        AirdropClientParts.register(modBus);
    }
}
