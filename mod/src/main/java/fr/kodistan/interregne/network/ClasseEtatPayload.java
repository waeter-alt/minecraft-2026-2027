package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the class whose outfit was received ("" if none) and whether the player chose « Plus tard ». Sent
 * at login and after every change.
 */
public record ClasseEtatPayload(String recue, boolean plusTard) implements CustomPacketPayload
{
    public static final Type<ClasseEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_etat"));

    public static final StreamCodec<ByteBuf, ClasseEtatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), ClasseEtatPayload::recue,
      ByteBufCodecs.BOOL, ClasseEtatPayload::plusTard,
      ClasseEtatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
