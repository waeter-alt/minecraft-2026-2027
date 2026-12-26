package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player picked this style in the gallery. The world keeps it ({@code colony.StylesJoueurs}).
 */
public record StyleChoisiPayload(String pack) implements CustomPacketPayload
{
    /** Longest name of a style kept. */
    public static final int MAX = 128;

    public static final Type<StyleChoisiPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "style_choisi"));

    public static final StreamCodec<ByteBuf, StyleChoisiPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(MAX), StyleChoisiPayload::pack,
      StyleChoisiPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
