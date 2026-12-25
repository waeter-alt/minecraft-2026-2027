package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player looks at his town from above (placing a building, tracing a wall) and does not see what
 * happens to him. Sent again every second while it lasts; what it is worth is the server's call ({@code pvp.VueAerienne}).
 */
public record VueAeriennePayload(boolean ouverte) implements CustomPacketPayload
{
    public static final Type<VueAeriennePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "vue_aerienne"));

    public static final StreamCodec<ByteBuf, VueAeriennePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, VueAeriennePayload::ouverte,
      VueAeriennePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
