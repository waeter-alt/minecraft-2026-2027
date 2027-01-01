package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.client.arena.builds.BoutonInventaire;
import fr.kodistan.interregne.client.arena.builds.EcranBuilds;
import fr.kodistan.interregne.network.ArenaBuildStatePayload;
import fr.kodistan.interregne.network.ArenaBuildsPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client side of the lent builds: keeps what the server said of them, opens and refreshes the screen, and puts « Reprendre
 * mon équipement » over the inventory.
 */
public final class BuildClientParts
{
    private static ArenaBuildStatePayload etat = ArenaBuildStatePayload.VIDE;

    private BuildClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> etat = ArenaBuildStatePayload.VIDE);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, BoutonInventaire::onInit);
    }

    /** The counter opens the screen. */
    public static void onBuilds(final ArenaBuildsPayload payload)
    {
        etat = payload.etat();
        EcranBuilds.ouvrir(payload);
    }

    /** The answer to a request, or a change of what is worn. */
    public static void onState(final ArenaBuildStatePayload payload)
    {
        etat = payload;
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof EcranBuilds ecran)
        {
            ecran.recevoir(payload);
        }
        else if (payload.refus().isPresent() && minecraft.player != null)
        {
            // Asked from the inventory: no place of its own to say why
            minecraft.player.displayClientMessage(payload.refus().get(), true);
        }
    }

    /** UiShot: what the inventory's button reads. */
    public static void demo(final ArenaBuildStatePayload faux)
    {
        etat = faux;
    }

    public static ArenaBuildStatePayload etat()
    {
        return etat;
    }
}
