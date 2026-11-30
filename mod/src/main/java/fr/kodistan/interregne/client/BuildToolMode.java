package fr.kodistan.interregne.client;

import fr.kodistan.interregne.network.PlacementModePayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The build mode's choice between "Construire maintenant" (places a hut and starts its construction at once) and "Poser le plan
 * seul" (only places the hut block). It is remembered for the whole game session.
 */
public final class BuildToolMode
{
    private static boolean buildNow = true;

    private BuildToolMode()
    {
    }

    public static boolean buildNow()
    {
        return buildNow;
    }

    public static void toggle()
    {
        buildNow = !buildNow;
    }

    /**
     * Tell the server which mode applies, just before a placement is sent.
     */
    public static void beforePlacement()
    {
        PacketDistributor.sendToServer(new PlacementModePayload(buildNow));
    }
}
