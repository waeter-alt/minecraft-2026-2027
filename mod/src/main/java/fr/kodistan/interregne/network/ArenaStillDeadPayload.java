package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: the respawn countdown is long over and nothing came; the server says again whether the player is alive. */
public record ArenaStillDeadPayload() implements CustomPacketPayload
{
    public static final Type<ArenaStillDeadPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_still_dead"));

    public static final StreamCodec<ByteBuf, ArenaStillDeadPayload> STREAM_CODEC = StreamCodec.unit(new ArenaStillDeadPayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
