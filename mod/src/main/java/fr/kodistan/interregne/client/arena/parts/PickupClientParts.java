package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.network.ArenaShakePayload;
import net.neoforged.bus.api.IEventBus;

/**
 * Client side of the pedestals and bonuses (T8, T9): pedestal renderer, Rage camera shake. Empty until its feature fills it (renderers on the mod bus, client listeners), from {@link #register}.
 */
public final class PickupClientParts
{
    private PickupClientParts()
    {
    }

    /** Called once from the mod constructor on a client, through {@link ArenaClientParts}. */
    public static void register(final IEventBus modBus)
    {
    }

    /** A raging player's heavy step nearby. */
    public static void onShake(final ArenaShakePayload payload)
    {
    }
}
