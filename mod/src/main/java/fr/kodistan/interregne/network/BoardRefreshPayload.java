package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: the dashboard being read asks for a fresh picture, which keeps it live while it is open.
 */
public record BoardRefreshPayload(BlockPos board) implements CustomPacketPayload
{
    public static final Type<BoardRefreshPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "board_refresh"));

    public static final StreamCodec<ByteBuf, BoardRefreshPayload> STREAM_CODEC =
      BlockPos.STREAM_CODEC.map(BoardRefreshPayload::new, BoardRefreshPayload::board);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
