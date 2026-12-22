package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client → serveur : annuler le dernier geste de terraformation de la ville. */
public record TerraAnnulerPayload(int ville) implements CustomPacketPayload
{
    public static final Type<TerraAnnulerPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_annuler"));

    public static final StreamCodec<ByteBuf, TerraAnnulerPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraAnnulerPayload::ville,
      TerraAnnulerPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
