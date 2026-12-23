package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the player at the keyboard or the mouse just now (a move, a jump, a blow, a look around). Sent at most
 * once a second while there is something to say, so the server knows a player is active even when their camera is
 * detached (Shoulder Surfing) and the server does not see their look move.
 */
public record ArenaActivityPayload() implements CustomPacketPayload
{
    public static final Type<ArenaActivityPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_activity"));

    public static final StreamCodec<io.netty.buffer.ByteBuf, ArenaActivityPayload> STREAM_CODEC = StreamCodec.unit(new ArenaActivityPayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
