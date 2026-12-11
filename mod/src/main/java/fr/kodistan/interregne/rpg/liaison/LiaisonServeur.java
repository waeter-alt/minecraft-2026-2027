package fr.kodistan.interregne.rpg.liaison;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Server side of the Spell Binding Table: purse check before binding, Couronnes paid once the spell is bound (docs/rpg-liaison.md). Only wired when Spell Engine is loaded (RpgCompat). Filled by lot 1.
 */
public final class LiaisonServeur
{
    private LiaisonServeur()
    {
    }

    public static void register(final IEventBus modBus)
    {
    }

    public static void registerPayloads(final PayloadRegistrar registrar)
    {
    }
}
