package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the board block at {@code pos}: {@link #POST} an announcement (dungeon or arena, number or 0
 * for any, an optional note), or {@link #WITHDRAW} your own.
 */
public record BoardActionPayload(BlockPos pos, int action, boolean dungeon, int target, String note) implements CustomPacketPayload
{
    public static final int POST     = 1;
    public static final int WITHDRAW = 2;

    public static final Type<BoardActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_tableau_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BoardActionPayload> STREAM_CODEC = StreamCodec.composite(
      BlockPos.STREAM_CODEC, BoardActionPayload::pos,
      ByteBufCodecs.VAR_INT, BoardActionPayload::action,
      ByteBufCodecs.BOOL, BoardActionPayload::dungeon,
      ByteBufCodecs.VAR_INT, BoardActionPayload::target,
      ByteBufCodecs.stringUtf8(96), BoardActionPayload::note,
      BoardActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
