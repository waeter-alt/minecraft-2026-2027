package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.client.arena.EtiquetteGuichet;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.VendorRenderer;
import fr.kodistan.interregne.client.arena.accueil.Accueil;
import fr.kodistan.interregne.client.arena.gimmick.AbyssesClientParts;
import fr.kodistan.interregne.client.arena.gimmick.CroissantClientParts;
import fr.kodistan.interregne.client.arena.gimmick.FeuClientParts;
import fr.kodistan.interregne.client.arena.gimmick.JungleClientParts;
import fr.kodistan.interregne.client.arena.gimmick.PiegeClientParts;
import fr.kodistan.interregne.client.arena.gimmick.PortesClientParts;
import fr.kodistan.interregne.client.arena.gimmick.TenebresClientParts;
import fr.kodistan.interregne.client.arena.giant.GiantClientParts;
import fr.kodistan.interregne.client.arena.giant.GiantHotbarLayer;
import fr.kodistan.interregne.client.arena.giant.GiantInput;
import fr.kodistan.interregne.client.arena.giant.StunClient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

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
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
          event -> event.registerEntityRenderer(ArenaKitParts.VENDOR.get(), VendorRenderer::new));
        PickupClientParts.register(modBus);
        BatClientParts.register(modBus);
        ReinforcementClientParts.register(modBus);
        AirdropClientParts.register(modBus);
        // Lots 5 to 8 (mod/docs/arenes-gameplay.md, 15): the shared HUD layer, the common features, one class per arena
        GimmickHudLayer.register(modBus);
        SafeZoneClientParts.register(modBus);
        ObjectiveClientParts.register(modBus);
        CommonClientParts.register(modBus);
        TrapClientParts.register(modBus);
        CroissantClientParts.register(modBus);
        FeuClientParts.register(modBus);
        JungleClientParts.register(modBus);
        PiegeClientParts.register(modBus);
        PortesClientParts.register(modBus);
        TenebresClientParts.register(modBus);
        AbyssesClientParts.register(modBus);
        ItemClientParts.register(modBus);
        MannequinClientParts.register(modBus);
        // The Rage's giant (docs/oneshot/arenes-geant-conception.md): its renderer, camera and wave subscribe by themselves
        GiantClientParts.register(modBus);
        StunClient.register(modBus);
        GiantInput.register(modBus);
        GiantHotbarLayer.register(modBus);
        // The lent builds and the match screen (docs/oneshot/arenes-combat-conception.md)
        BuildClientParts.register(modBus);
        MatchClientParts.register(modBus);
        GimmickHudLayer.add(Accueil.bulle());
        // Last: it keeps out of the markers
        GimmickHudLayer.add(new EtiquetteGuichet());
    }
}
