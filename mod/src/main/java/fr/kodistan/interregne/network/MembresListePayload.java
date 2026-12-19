package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: asks for the players this player may invite; answered by a {@link MembresJoueursPayload}. */
public record MembresListePayload() implements CustomPacketPayload
{
    public static final Type<MembresListePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_liste"));

    public static final StreamCodec<ByteBuf, MembresListePayload> STREAM_CODEC = StreamCodec.unit(new MembresListePayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
