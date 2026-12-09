package fr.kodistan.interregne.arena.gimmick;

import net.neoforged.bus.api.IEventBus;

/**
 * Registration of what the gimmick of Ténèbres adds (its DeferredRegisters, {@code /arene dev} sub-commands and
 * listeners), called once from {@code ArenaRegistries}: the arena's task never edits a shared register.
 */
public final class TenebresParts
{
    private TenebresParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
