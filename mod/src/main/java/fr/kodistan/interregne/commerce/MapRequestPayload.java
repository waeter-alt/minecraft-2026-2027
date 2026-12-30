package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the kingdom map is open and wants fresh positions. The answer is the same for everyone.
 *
 * @param traces the version of the lines it already holds ({@link MapTracesPayload}), 0 for none
 */
public record MapRequestPayload(int traces) implements CustomPacketPayload
{
    public static final Type<MapRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "map_request"));

    public static final StreamCodec<ByteBuf, MapRequestPayload> STREAM_CODEC = ByteBufCodecs.INT.map(MapRequestPayload::new, MapRequestPayload::traces);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
