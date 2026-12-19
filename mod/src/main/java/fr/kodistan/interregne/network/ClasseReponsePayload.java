package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: answer to {@link ClasseChoisirPayload}. {@code ok} means the outfit was given (the screen plays its
 * animation); otherwise {@code refus} is the reason to show in the banner.
 */
public record ClasseReponsePayload(boolean ok, String classe, String refus) implements CustomPacketPayload
{
    public static final Type<ClasseReponsePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_reponse"));

    public static final StreamCodec<ByteBuf, ClasseReponsePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, ClasseReponsePayload::ok,
      ByteBufCodecs.stringUtf8(64), ClasseReponsePayload::classe,
      ByteBufCodecs.stringUtf8(256), ClasseReponsePayload::refus,
      ClasseReponsePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
