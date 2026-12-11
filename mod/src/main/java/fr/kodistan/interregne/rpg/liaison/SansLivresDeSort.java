package fr.kodistan.interregne.rpg.liaison;

import net.neoforged.bus.api.IEventBus;

/**
 * Keeps spell books out of loot (global loot modifier) while leaving them in the creative tab (docs/rpg-liaison.md). Registered even without Spell Engine: no Spell Engine type here, and the codec must exist whenever our global_loot_modifiers.json names it. Filled by lot 1.
 */
public final class SansLivresDeSort
{
    private SansLivresDeSort()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
