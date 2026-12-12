package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.gimmick.AbyssesClientParts;
import fr.kodistan.interregne.client.arena.gimmick.CroissantClientParts;
import fr.kodistan.interregne.client.arena.gimmick.FeuClientParts;
import fr.kodistan.interregne.client.arena.gimmick.JungleClientParts;
import fr.kodistan.interregne.client.arena.gimmick.PiegeClientParts;
import fr.kodistan.interregne.client.arena.gimmick.PortesClientParts;
import fr.kodistan.interregne.client.arena.gimmick.TenebresClientParts;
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
    }
}
