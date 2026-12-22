package fr.kodistan.interregne.client.hut.membres;

import net.neoforged.bus.api.IEventBus;

/**
 * Single client entry point of the town-members feature, called from the mod constructor on a client. Each part
 * registers its own events in its own class, so the agents of this lot never edit the same file.
 */
public final class MembresClient
{
    public static void init(final IEventBus modBus)
    {
        MembresScreenInit.init(modBus);
        InvitationInit.init(modBus);
    }

    private MembresClient()
    {
    }
}
