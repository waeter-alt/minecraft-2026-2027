package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Work site "église" (n° 11 and 16): the cathedral with its bell tower and its portal hall, and the group board in
 * front of it. This class is the only way in for the shared files: the registry line, the mod-bus line and the
 * payload line.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Eglise
{
    public static final String CATHEDRALE      = "cathedrale";
    public static final String TABLEAU_GROUPES = "tableau_des_groupes";

    private Eglise()
    {
    }

    /**
     * Joins the church to the plan's element. The group board is withdrawn from the plan for now (Duncan, 2026-12-03):
     * its structure and its block stay registered, so worlds that already hold one keep working, but no element builds it.
     */
    public static void register(final CiteRegistry r)
    {
        r.structure(CATHEDRALE, CiteRegistry.BATIMENTS, new Cathedrale());
        r.element("eglise_et_clocher_portails", CATHEDRALE);
        r.structure(TABLEAU_GROUPES, CiteRegistry.BATIMENTS, new TableauGroupes());
    }

    public static void register(final IEventBus modBus)
    {
        EgliseBlocks.register(modBus);
    }

    public static void registerPayloads(final PayloadRegistrar r)
    {
        PortalService.register(r);
        GroupBoardService.register(r);
    }

    /**
     * The portal keeper opens the portal list instead of a shop.
     */
    @SubscribeEvent
    public static void onCommonSetup(final FMLCommonSetupEvent event)
    {
        event.enqueueWork(() -> ShopBehaviour.register(PortalService.KEEPER, new ShopBehaviour()
        {
            @Override
            public boolean interact(final ServerPlayer player, final ShopkeeperEntity vendor)
            {
                PortalService.open(player, vendor, "", true);
                return true;
            }
        }));
    }
}
