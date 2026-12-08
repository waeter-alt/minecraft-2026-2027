package fr.kodistan.interregne.cite.eglise;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client: the group board as this player sees it (live announcements, newest first). Opens the window, or
 * refreshes it after an action with {@code notice} (empty for none; {@code ok} false for a refusal).
 */
public record BoardStatePayload(BlockPos pos, List<Row> posts, String notice, boolean ok) implements CustomPacketPayload
{
    /**
     * @param remaining ticks before it expires;
     * @param mine      whether this player wrote it.
     */
    public record Row(String name, boolean dungeon, int target, String note, int remaining, boolean mine)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.STRING_UTF8, Row::name,
          ByteBufCodecs.BOOL, Row::dungeon,
          ByteBufCodecs.VAR_INT, Row::target,
          ByteBufCodecs.STRING_UTF8, Row::note,
          ByteBufCodecs.VAR_INT, Row::remaining,
          ByteBufCodecs.BOOL, Row::mine,
          Row::new);
    }

    public static final Type<BoardStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_tableau_etat"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BoardStatePayload> STREAM_CODEC = StreamCodec.composite(
      BlockPos.STREAM_CODEC, BoardStatePayload::pos,
      Row.STREAM_CODEC.apply(ByteBufCodecs.list()), BoardStatePayload::posts,
      ByteBufCodecs.STRING_UTF8, BoardStatePayload::notice,
      ByteBufCodecs.BOOL, BoardStatePayload::ok,
      BoardStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
