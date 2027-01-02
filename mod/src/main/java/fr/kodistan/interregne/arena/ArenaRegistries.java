package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.arena.build.ArenaBuildParts;
import fr.kodistan.interregne.arena.giant.ArenaGiantParts;
import fr.kodistan.interregne.arena.gimmick.AbyssesParts;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.arena.gimmick.CroissantParts;
import fr.kodistan.interregne.arena.gimmick.FeuParts;
import fr.kodistan.interregne.arena.gimmick.JungleParts;
import fr.kodistan.interregne.arena.gimmick.PiegeParts;
import fr.kodistan.interregne.arena.gimmick.PortesParts;
import fr.kodistan.interregne.arena.gimmick.TenebresParts;
import fr.kodistan.interregne.arena.match.ArenaMatchParts;
import net.neoforged.bus.api.IEventBus;

/**
 * Registration of everything the arena adds (blocks, items, entities, block entities), one class of parts per feature,
 * each with its own DeferredRegisters and hooks. Features never edit this class nor each other's parts: two tasks
 * working at the same time never touch the same file (docs/oneshot/mode-pvp-conception.md, 16). The client side
 * (renderers) is {@code client.arena.parts.ArenaClientParts}.
 */
public final class ArenaRegistries
{
    private ArenaRegistries()
    {
    }

    /** From the mod constructor: DeferredRegisters on the mod bus, and each feature's hooks into the shared points. */
    public static void register(final IEventBus modBus)
    {
        ArenaKitParts.register(modBus);
        ArenaPickupParts.register(modBus);
        ArenaBatParts.register(modBus);
        ArenaReinforcementParts.register(modBus);
        ArenaAirdropParts.register(modBus);
        // Lots 5 to 8 (mod/docs/arenes-gameplay.md, 15): the shared scheduler, the common features, one class per arena
        ArenaEvents.register();
        ArenaSafeZoneParts.register(modBus);
        ArenaObjectiveParts.register(modBus);
        ArenaCommonParts.register(modBus);
        ArenaTrapParts.register(modBus);
        CroissantParts.register(modBus);
        FeuParts.register(modBus);
        JungleParts.register(modBus);
        PiegeParts.register(modBus);
        PortesParts.register(modBus);
        TenebresParts.register(modBus);
        AbyssesParts.register(modBus);
        // Retours 1, point 10: the pedestals' arena items and effects
        ArenaItemParts.register(modBus);
        // The Rage turned into a playable giant (docs/oneshot/arenes-geant-conception.md)
        ArenaGiantParts.register(modBus);
        ArenaAccueil.register();
        // The lent builds and the match screen (docs/oneshot/arenes-combat-conception.md)
        ArenaBuildParts.register(modBus);
        ArenaMatchParts.register(modBus);
    }
}
