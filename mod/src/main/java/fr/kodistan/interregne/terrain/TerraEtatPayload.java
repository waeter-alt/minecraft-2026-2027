package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Serveur → ce joueur : l'état de son outil de terraformation.
 *
 * @param annulables     gestes qu'il peut annuler
 * @param retablissables gestes qu'il peut rétablir
 * @param bloque         la dernière passe n'a rien pu changer
 * @param occupe         une annulation ou un rétablissement est en cours : boutons gris, passes ignorées
 * @param gardees        colonnes non rendues par la dernière annulation ou le dernier rétablissement (on a bâti dessus)
 * @param raison         rang de la {@link Brosse.Raison} de ce blocage
 */
public record TerraEtatPayload(int annulables, int retablissables, boolean bloque, boolean occupe, int gardees, int raison) implements CustomPacketPayload
{
    public static final Type<TerraEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_etat"));

    public static final TerraEtatPayload VIDE = new TerraEtatPayload(0, 0, false, false, 0, 0);

    public static final StreamCodec<ByteBuf, TerraEtatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraEtatPayload::annulables,
      ByteBufCodecs.VAR_INT, TerraEtatPayload::retablissables,
      ByteBufCodecs.BOOL, TerraEtatPayload::bloque,
      ByteBufCodecs.BOOL, TerraEtatPayload::occupe,
      ByteBufCodecs.VAR_INT, TerraEtatPayload::gardees,
      ByteBufCodecs.VAR_INT, TerraEtatPayload::raison,
      TerraEtatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
