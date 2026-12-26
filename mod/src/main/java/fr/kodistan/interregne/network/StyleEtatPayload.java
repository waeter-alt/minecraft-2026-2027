package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client, at login: the style this player chose in this world, empty when he has not chosen yet.
 */
public record StyleEtatPayload(String pack) implements CustomPacketPayload
{
    public static final Type<StyleEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "style_etat"));

    public static final StreamCodec<ByteBuf, StyleEtatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(StyleChoisiPayload.MAX), StyleEtatPayload::pack,
      StyleEtatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
