package fr.kodistan.interregne.politics.membres;

import fr.kodistan.interregne.network.MembresActionPayload;
import fr.kodistan.interregne.network.MembresListePayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server side of the town members: invitations, leaving, sending away. (Skeleton: filled next.) */
public final class Membres
{
    /** Lot 4 turns the last member's leaving into abandoning the town. */
    public static final boolean ABANDON_ACTIF = false;

    static void onAction(final MembresActionPayload payload, final IPayloadContext context)
    {
    }

    static void onListe(final MembresListePayload payload, final IPayloadContext context)
    {
    }

    private Membres()
    {
    }
}
