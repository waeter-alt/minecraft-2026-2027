package fr.kodistan.interregne.deplacement;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;

/**
 * Client vers serveur : déplacer ce bâtiment, ou seulement dire si ce serait accepté. Le serveur revérifie tout.
 *
 * @param ville       numéro de la ville, dans la dimension du joueur
 * @param batiment    position actuelle de la hutte
 * @param ancre       position voulue de la hutte
 * @param rotation    quart de tour ajouté au sens actuel du bâtiment, pas un sens absolu
 * @param averti      le joueur a vu l'avertissement sur ses blocs à l'intérieur
 * @param controle    vrai : contrôle seul, rien ne bouge ; faux : exécution
 */
public record DeplacementDemandePayload(int ville, BlockPos batiment, BlockPos ancre, Rotation rotation, boolean averti, boolean controle)
  implements CustomPacketPayload
{
    public static final Type<DeplacementDemandePayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "deplacement_demande"));

    public static final StreamCodec<ByteBuf, DeplacementDemandePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, DeplacementDemandePayload::ville,
      BlockPos.STREAM_CODEC, DeplacementDemandePayload::batiment,
      BlockPos.STREAM_CODEC, DeplacementDemandePayload::ancre,
      ByteBufCodecs.idMapper(i -> Rotation.values()[Math.floorMod(i, Rotation.values().length)], Rotation::ordinal), DeplacementDemandePayload::rotation,
      ByteBufCodecs.BOOL, DeplacementDemandePayload::averti,
      ByteBufCodecs.BOOL, DeplacementDemandePayload::controle,
      DeplacementDemandePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
