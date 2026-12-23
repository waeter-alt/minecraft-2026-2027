package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: the server turned a wall order down, and why, in the player's words. The planner hides the chat, so
 * it writes the reason above its main button; with the planner closed the reason goes to the chat.
 */
public record WallRefusPayload(String message) implements CustomPacketPayload
{
    public static final Type<WallRefusPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "wall_refus"));

    public static final StreamCodec<ByteBuf, WallRefusPayload> STREAM_CODEC =
      ByteBufCodecs.STRING_UTF8.map(WallRefusPayload::new, WallRefusPayload::message);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
