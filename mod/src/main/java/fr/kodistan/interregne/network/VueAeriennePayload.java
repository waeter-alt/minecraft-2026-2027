package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player looks at his town from above (placing a building, tracing a wall) and does not see what
 * happens to him. {@code x} and {@code z} are the chunk he looks at: the server shows him that ground
 * ({@code pvp.VueVille}). Sent again every second while it lasts, and as the view moves; what it is worth is the server's call ({@code pvp.VueAerienne}).
 */
public record VueAeriennePayload(boolean ouverte, int x, int z) implements CustomPacketPayload
{
    public static final Type<VueAeriennePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "vue_aerienne"));

    public static final StreamCodec<ByteBuf, VueAeriennePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BOOL, VueAeriennePayload::ouverte,
      ByteBufCodecs.VAR_INT, VueAeriennePayload::x,
      ByteBufCodecs.VAR_INT, VueAeriennePayload::z,
      VueAeriennePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
