package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.ecurie.EnSelleClient;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.ecurie.Ecuries;
import fr.kodistan.interregne.ecurie.PremierCheval;
import fr.kodistan.interregne.ecurie.PremierChevalPayload;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.EntityHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The free horse's step on the client: shown only before the town, inside the imperial city's walls. Past the drawbridge it
 * steps aside, horse or not, and « Fonde ta ville » takes over.
 */
public final class PremierChevalClient
{
    @Nullable
    private static PremierChevalPayload recu;

    private PremierChevalClient()
    {
    }

    public static void receive(@Nullable final PremierChevalPayload payload)
    {
        recu = payload;
    }

    public static int etape()
    {
        final Parcours.Objectif suivi = recu == null || recu.etape() == PremierCheval.RIEN || !ClientTutorial.actif() || ClientTutorial.villeFondee()
                                          ? null : ClientTutorial.suivi();
        return suivi != null && suivi.id().equals(Parcours.FONDER) && ClientTutorial.dansLesMurs() ? recu.etape() : PremierCheval.RIEN;
    }

    /** The dealer, while he is who to go to. */
    @Nullable
    static BlockPos cible()
    {
        final int etape = etape();
        return etape == PremierCheval.PARLER || etape == PremierCheval.CHOISIR ? recu.marchand().above() : null;
    }

    /** The crosshair is on the dealer, within reach. */
    static boolean parler()
    {
        return cible() != null && Minecraft.getInstance().hitResult instanceof EntityHitResult hit
                 && hit.getEntity() instanceof ShopkeeperEntity vendeur && Ecuries.MARCHAND.equals(vendeur.vendor());
    }

    /** What the card and the gesture read ({@link fr.kodistan.interregne.client.tutorial.conseils.Cartes#CHEVAL}). */
    static Map<String, String> faits()
    {
        final int etape = etape();
        if (etape == PremierCheval.RIEN)
        {
            return Map.of();
        }
        return Map.of("cheval", Integer.toString(etape), "marchand", parler() ? "oui" : "non", "sifflet", EnSelleClient.toucheSifflet());
    }
}
