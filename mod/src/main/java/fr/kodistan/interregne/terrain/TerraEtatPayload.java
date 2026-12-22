package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur → membres de la ville : le dernier geste de terraformation peut-il être annulé. */
public record TerraEtatPayload(int ville, boolean annulable) implements CustomPacketPayload
{
    public static final Type<TerraEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_etat"));

    public static final StreamCodec<ByteBuf, TerraEtatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraEtatPayload::ville,
      ByteBufCodecs.BOOL, TerraEtatPayload::annulable,
      TerraEtatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
