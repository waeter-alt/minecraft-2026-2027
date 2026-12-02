package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Client to server: lay this path, traced by hand, for the colony. {@code points} are flat x, z pairs, in order. The server
 * works the line, the price and every check out again; it takes nothing else from the client.
 */
public record HandPathPayload(int colony, List<Integer> points) implements CustomPacketPayload
{
    public static final Type<HandPathPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "hand_path"));

    public static final StreamCodec<ByteBuf, HandPathPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, HandPathPayload::colony,
      ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(2 * HandPath.MAX_POINTS)), HandPathPayload::points,
      HandPathPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
