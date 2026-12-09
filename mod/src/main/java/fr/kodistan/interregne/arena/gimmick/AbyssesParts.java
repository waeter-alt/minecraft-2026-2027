package fr.kodistan.interregne.arena.gimmick;

import net.neoforged.bus.api.IEventBus;

/**
 * Registration of what the gimmick of Abysses adds (its DeferredRegisters, {@code /arene dev} sub-commands and
 * listeners), called once from {@code ArenaRegistries}: the arena's task never edits a shared register.
 */
public final class AbyssesParts
{
    private AbyssesParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }
}
