package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the class whose outfit was received ("" if none), whether the player chose « Plus tard », and the
 * skill tree's bubbles already dismissed for good (« Compris » on « Plus tard », « Ta voie est ouverte » seen). Sent at
 * login and after every change.
 */
public record ClasseEtatPayload(String recue, boolean plusTard, boolean tardCompris, boolean ouverteVue) implements CustomPacketPayload
{
    public static final Type<ClasseEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_etat"));

    public static final StreamCodec<ByteBuf, ClasseEtatPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64), ClasseEtatPayload::recue,
      ByteBufCodecs.BOOL, ClasseEtatPayload::plusTard,
      ByteBufCodecs.BOOL, ClasseEtatPayload::tardCompris,
      ByteBufCodecs.BOOL, ClasseEtatPayload::ouverteVue,
      ClasseEtatPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
