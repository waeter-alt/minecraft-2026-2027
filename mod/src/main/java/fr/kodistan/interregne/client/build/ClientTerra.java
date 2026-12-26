package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.terrain.Brosse;
import fr.kodistan.interregne.terrain.TerraEtatPayload;
import net.minecraft.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * Ce que le serveur dit de l'outil de terraformation de ce joueur : gestes annulables et rétablissables, dernière passe
 * bloquée, annulation en cours, colonnes gardées par la dernière annulation.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ClientTerra
{
    /** Durée pendant laquelle le contour reste rouge après une passe bloquée. */
    public static final long BLOQUE_MS = 500;

    private static TerraEtatPayload etat = TerraEtatPayload.VIDE;
    private static boolean aBloque;
    private static long bloqueA;

    private ClientTerra()
    {
    }

    /** Lu par l'ancien outil (T8 le remplace) : l'historique est au joueur, plus à la ville. */
    public static boolean annulable(final int ville)
    {
        return etat.annulables() > 0;
    }

    public static int annulables()
    {
        return etat.annulables();
    }

    public static int retablissables()
    {
        return etat.retablissables();
    }

    /** Vrai pendant {@link #BLOQUE_MS} après une passe qui n'a rien pu changer. */
    public static boolean bloque()
    {
        return aBloque && Util.getMillis() - bloqueA < BLOQUE_MS;
    }

    /** Pourquoi la dernière passe n'a rien pu changer. */
    public static Brosse.Raison raison()
    {
        final Brosse.Raison[] r = Brosse.Raison.values();
        return etat.raison() > 0 && etat.raison() < r.length ? r[etat.raison()] : Brosse.Raison.AUCUNE;
    }

    public static boolean occupe()
    {
        return etat.occupe();
    }

    public static int gardees()
    {
        return etat.gardees();
    }

    public static void put(final TerraEtatPayload nouveau)
    {
        etat = nouveau;
        if (nouveau.bloque())
        {
            aBloque = true;
            bloqueA = Util.getMillis();
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        etat = TerraEtatPayload.VIDE;
        aBloque = false;
    }
}
