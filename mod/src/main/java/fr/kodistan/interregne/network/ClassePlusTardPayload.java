package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player closed the class gallery with « Plus tard ». Remembered, so K opens the tree next time.
 */
public record ClassePlusTardPayload() implements CustomPacketPayload
{
    public static final Type<ClassePlusTardPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "classe_plus_tard"));

    public static final StreamCodec<ByteBuf, ClassePlusTardPayload> STREAM_CODEC = StreamCodec.unit(new ClassePlusTardPayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
