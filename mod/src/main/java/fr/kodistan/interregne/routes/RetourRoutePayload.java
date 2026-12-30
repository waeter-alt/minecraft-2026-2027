package fr.kodistan.interregne.routes;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: whether the tutorial's war road waits for this player to come home before it goes.
 */
public record RetourRoutePayload(boolean attendu) implements CustomPacketPayload
{
    public static final Type<RetourRoutePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "retour_route"));

    public static final StreamCodec<ByteBuf, RetourRoutePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, RetourRoutePayload::attendu,
      RetourRoutePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
