package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: « Quitter l'arène » in the counter's kit menu. The server applies the rule of /arene quitter, never
 * the button's state (ArenaKitParts.onLeave).
 */
public record ArenaLeavePayload() implements CustomPacketPayload
{
    public static final Type<ArenaLeavePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_leave"));

    public static final StreamCodec<ByteBuf, ArenaLeavePayload> STREAM_CODEC = StreamCodec.unit(new ArenaLeavePayload());

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
