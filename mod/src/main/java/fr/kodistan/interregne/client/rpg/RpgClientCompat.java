package fr.kodistan.interregne.client.rpg;

import fr.kodistan.interregne.client.rpg.liaison.TableLiaisonClient;
import fr.kodistan.interregne.client.rpg.niveau.MonteeNiveauClient;
import net.neoforged.bus.api.IEventBus;

/**
 * Client half of RpgCompat: only called on a client, with what RpgCompat found loaded.
 */
public final class RpgClientCompat
{
    private RpgClientCompat()
    {
    }

    public static void register(final IEventBus modBus, final boolean spellEngine, final boolean puffishSkills)
    {
        if (spellEngine)
        {
            TableLiaisonClient.register(modBus);
        }
        if (puffishSkills)
        {
            MonteeNiveauClient.register(modBus);
        }
    }
}
