package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: « Rembourser les points investis » confirmed on the skill tree.
 */
public record ArbreRemiseAZeroPayload() implements CustomPacketPayload
{
    public static final Type<ArbreRemiseAZeroPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arbre_remise_a_zero"));

    public static final StreamCodec<ByteBuf, ArbreRemiseAZeroPayload> STREAM_CODEC = StreamCodec.unit(new ArbreRemiseAZeroPayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
