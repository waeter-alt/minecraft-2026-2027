package fr.kodistan.interregne.arena;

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
    }
}
