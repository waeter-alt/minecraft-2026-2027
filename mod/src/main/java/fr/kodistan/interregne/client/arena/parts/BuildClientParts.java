package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the lent builds: keeps what the server said of them. The screen and the inventory's button are still
 * to be opened from here.
 */
public final class BuildClientParts
{
    private static ArenaBuildStatePayload etat = ArenaBuildStatePayload.VIDE;

    private BuildClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> etat = ArenaBuildStatePayload.VIDE);
    }

    /** The counter opens the screen. */
    public static void onBuilds(final ArenaBuildsPayload payload)
    {
        onState(payload.etat());
    }

    /** The answer to a request, or a change of what is worn. */
    public static void onState(final ArenaBuildStatePayload payload)
    {
        etat = payload;
    }

    public static ArenaBuildStatePayload etat()
    {
        return etat;
    }
}
