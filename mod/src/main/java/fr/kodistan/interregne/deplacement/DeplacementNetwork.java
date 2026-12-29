package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.BiConsumer;

/**
 * Les messages du déplacement, enregistrés ici pour ne pas toucher à InterregneMod. Le client donne son récepteur par
 * {@code Net.onClient(DeplacementReponsePayload.TYPE, ...)} : cette classe ne nomme jamais une classe client.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class DeplacementNetwork
{
    /** Tant que rien n'est branché : une réponse quand même, sinon l'écran du joueur attendrait sans fin. */
    private static final BiConsumer<ServerPlayer, DeplacementDemandePayload> NON_BRANCHE = (player, demande) ->
      repondre(player, DeplacementReponsePayload.refus(demande, Component.literal("Impossible pour l'instant, réessaie.")));

    private static volatile BiConsumer<ServerPlayer, DeplacementDemandePayload> serveur = NON_BRANCHE;

    private DeplacementNetwork()
    {
    }

    @SubscribeEvent
    public static void onRegister(final RegisterPayloadHandlersEvent event)
    {
        final PayloadRegistrar r = event.registrar("1");
        r.playToServer(DeplacementDemandePayload.TYPE, DeplacementDemandePayload.STREAM_CODEC, (demande, context) -> {
            if (context.player() instanceof ServerPlayer player)
            {
                recevoir(player, demande);
            }
        });
        Net.toClientDelegated(r, DeplacementReponsePayload.TYPE, DeplacementReponsePayload.STREAM_CODEC);
    }

    /** Ce que le serveur fait d'une demande, sur son fil principal. Remplace le traitement précédent. */
    public static void brancher(final BiConsumer<ServerPlayer, DeplacementDemandePayload> traitement)
    {
        serveur = traitement;
    }

    /** L'entrée du serveur, réseau ou test. */
    public static void recevoir(final ServerPlayer player, final DeplacementDemandePayload demande)
    {
        serveur.accept(player, demande);
    }

    public static void repondre(final ServerPlayer player, final DeplacementReponsePayload reponse)
    {
        PacketDistributor.sendToPlayer(player, reponse);
    }
}
