package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Client → serveur : un geste de l'outil de terraformation (conception C6). {@code mode} = rang de {@link Pinceau.Mode} ;
 * {@code cote} = un des trois pinceaux de la config ; {@code valeur} = Y visé (Aplanir) ou pas (Élever), ignorée pour
 * Lisser ; {@code centres} = paires x, z à plat, {@link Pinceau#MAX_ZONES} au plus. Le serveur revalide tout
 * ({@link Terraformation#refus}) et ne lit ni prix ni blocs chez le client.
 */
public record TerraPayload(int ville, int mode, int cote, int valeur, List<Integer> centres) implements CustomPacketPayload
{
    public static final Type<TerraPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_geste"));

    public static final StreamCodec<ByteBuf, TerraPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraPayload::ville,
      ByteBufCodecs.VAR_INT, TerraPayload::mode,
      ByteBufCodecs.VAR_INT, TerraPayload::cote,
      ByteBufCodecs.INT, TerraPayload::valeur,
      ByteBufCodecs.INT.apply(ByteBufCodecs.list(2 * Pinceau.MAX_ZONES)), TerraPayload::centres,
      TerraPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
