package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Serveur vers ce joueur : la réponse à une {@link DeplacementDemandePayload}.
 *
 * <ul>
 *   <li>accord sur une exécution : le bâtiment a bougé ;</li>
 *   <li>accord sur un contrôle : il pourrait bouger, {@code blocs} dit s'il faudra avertir ;</li>
 *   <li>pas d'accord et {@code blocs} non nul ({@link #avertir()}) : rien n'a bougé, l'avertissement n'avait pas été vu ;</li>
 *   <li>sinon : refus, {@code message} dit pourquoi.</li>
 * </ul>
 *
 * @param demande   la demande d'origine, pour qu'une réponse en retard ne soit pas prise pour celle qu'on attend
 * @param message   raison du refus, vide sinon
 * @param blocs     nombre de blocs du joueur dans le bâtiment
 * @param positions où ils sont, avant déplacement, ou ceux qui gênent à l'arrivée pour un refus ; les {@link #MAX_POSITIONS} premiers seulement, {@code blocs} garde le vrai compte
 */
public record DeplacementReponsePayload(DeplacementDemandePayload demande, boolean accord, Component message, int blocs, List<BlockPos> positions)
  implements CustomPacketPayload
{
    /** Assez pour surligner ; au-delà le message grossirait sans rien apprendre au joueur. */
    public static final int MAX_POSITIONS = 1024;

    public static final Type<DeplacementReponsePayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "deplacement_reponse"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DeplacementReponsePayload> STREAM_CODEC = StreamCodec.composite(
      DeplacementDemandePayload.STREAM_CODEC, DeplacementReponsePayload::demande,
      ByteBufCodecs.BOOL, DeplacementReponsePayload::accord,
      ComponentSerialization.STREAM_CODEC, DeplacementReponsePayload::message,
      ByteBufCodecs.VAR_INT, DeplacementReponsePayload::blocs,
      BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_POSITIONS)), DeplacementReponsePayload::positions,
      DeplacementReponsePayload::new);

    public DeplacementReponsePayload
    {
        positions = List.copyOf(positions.size() > MAX_POSITIONS ? positions.subList(0, MAX_POSITIONS) : positions);
    }

    public static DeplacementReponsePayload accord(final DeplacementDemandePayload demande, final List<BlockPos> blocsDuJoueur)
    {
        return new DeplacementReponsePayload(demande, true, Component.empty(), blocsDuJoueur.size(), blocsDuJoueur);
    }

    public static DeplacementReponsePayload refus(final DeplacementDemandePayload demande, final Component raison)
    {
        return refus(demande, raison, List.of());
    }

    /** @param genants les blocs qui gênent à l'arrivée, montrés au joueur */
    public static DeplacementReponsePayload refus(final DeplacementDemandePayload demande, final Component raison, final List<BlockPos> genants)
    {
        return new DeplacementReponsePayload(demande, false, raison, 0, genants);
    }

    /** Une exécution demandée sans avoir vu l'avertissement, alors qu'il y a des blocs du joueur. */
    public static DeplacementReponsePayload avertissement(final DeplacementDemandePayload demande, final List<BlockPos> blocsDuJoueur)
    {
        return new DeplacementReponsePayload(demande, false, Component.empty(), blocsDuJoueur.size(), blocsDuJoueur);
    }

    public boolean avertir()
    {
        return !accord && blocs > 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
