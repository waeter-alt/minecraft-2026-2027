package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaGiantDevPayload;

/**
 * The giant puppet of the RouteShot captures ({@code /arene dev geant}, docs/oneshot/arenes-geant-conception.md 4.8).
 * Only the payload's entry point for now: the puppet itself comes with the giant's renderer.
 */
public final class GiantPuppet
{
    private GiantPuppet()
    {
    }

    public static void onDev(final ArenaGiantDevPayload payload)
    {
        InterregneMod.LOGGER.info("Géant : pantin « {} » demandé en {} {} {}, pas encore dessiné", payload.state(), payload.x(), payload.y(), payload.z());
    }

    static void reset()
    {
    }
}
