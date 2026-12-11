package fr.kodistan.interregne.rpg.niveau;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Detects skill tree level-ups and tells the player's client to play the level-up screen (docs/rpg-niveau.md). Only wired when Pufferfish's Skills is loaded (RpgCompat). Filled by lot 3.
 */
public final class MonteeNiveauServeur
{
    private MonteeNiveauServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
    }
}
