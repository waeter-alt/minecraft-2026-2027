package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.MarketSites;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Records the city's south gate (where the roads to the Empire end) as soon as the server has started, before
 * {@link ImperialMarketSeed}: a world with a city then has its destination and gets no Entrepôts de la Couronne block
 * set by the spawn. {@link ImperialGate#docks} records it anyway at its first need (a city generated later).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class PorteSudSeed
{
    private PorteSudSeed()
    {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        // The GameTests have no city: nothing to record, and their worlds must keep the markets as destinations
        if (server instanceof GameTestServer)
        {
            return;
        }
        final boolean known = MarketSites.get(server).porteSud() != null;
        final BlockPos porte = ImperialGate.porteSud(server.overworld());
        if (porte != null && !known)
        {
            InterregneMod.LOGGER.info("[route impériale] porte sud de la Cité impériale enregistrée en {}", porte.toShortString());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        MarketSites.oublierCourante();
    }
}
