package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client → serveur : le clic est relâché, le geste est fini. Sans lui, le geste se ferme seul après 10 ticks sans passe. */
public record TerraFinPayload(int geste) implements CustomPacketPayload
{
    public static final Type<TerraFinPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_fin"));

    public static final StreamCodec<ByteBuf, TerraFinPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, TerraFinPayload::geste,
      TerraFinPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
