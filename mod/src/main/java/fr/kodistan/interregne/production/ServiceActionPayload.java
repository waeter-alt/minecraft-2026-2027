package fr.kodistan.interregne.production;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, from a service hut's window (composter, hospital, school, library): {@link #OPEN} asks for its state,
 * {@link #CURE_ALL} pays the hospital to cure every sick citizen; both answer with the state.
 */
public record ServiceActionPayload(int colony, BlockPos hut, int action) implements CustomPacketPayload
{
    public static final int OPEN     = 0;
    public static final int CURE_ALL = 1;

    public static final Type<ServiceActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "service_action"));

    public static final StreamCodec<ByteBuf, ServiceActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ServiceActionPayload::colony,
      BlockPos.STREAM_CODEC, ServiceActionPayload::hut,
      ByteBufCodecs.VAR_INT, ServiceActionPayload::action,
      ServiceActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
