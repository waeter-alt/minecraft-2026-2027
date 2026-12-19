package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player confirms a class on the class screen. The server answers with
 * {@link ClasseReponsePayload}; the free outfit is given once per player, whatever the client sends.
 */
public record ClasseChoisirPayload(String id) implements CustomPacketPayload
{
    public static final Type<ClasseChoisirPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_choisir"));

    public static final StreamCodec<ByteBuf, ClasseChoisirPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), ClasseChoisirPayload::id,
      ClasseChoisirPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
