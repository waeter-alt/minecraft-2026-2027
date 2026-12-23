package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → serveur : annuler ({@code retablir} faux) ou rétablir le dernier geste du joueur dans cette ville.
 */
public record TerraHistoirePayload(int ville, boolean retablir) implements CustomPacketPayload
{
    public static final Type<TerraHistoirePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_histoire"));

    public static final StreamCodec<ByteBuf, TerraHistoirePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraHistoirePayload::ville,
      ByteBufCodecs.BOOL, TerraHistoirePayload::retablir,
      TerraHistoirePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
