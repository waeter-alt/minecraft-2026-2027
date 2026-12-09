package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: an operation at a Mine à couronnes, from its hut window. {@code hits} and {@code shots} are a game of
 * Les filons' score, only read with {@link #COLLECT_BONUS}: the server bounds them and works out the bonus itself.
 */
public record MineActionPayload(BlockPos mine, int action, int hits, int shots) implements CustomPacketPayload
{
    /**
     * Pour the mine's gold into the colony treasury, as much as it takes.
     */
    public static final int COLLECT = 0;

    /**
     * A game of Les filons starts: the server notes when, to judge the score it will be sent.
     */
    public static final int GAME_START = 1;

    /**
     * Collect with the bonus of the game just played.
     */
    public static final int COLLECT_BONUS = 2;

    public static final Type<MineActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "mine_action"));

    public static final StreamCodec<ByteBuf, MineActionPayload> STREAM_CODEC = StreamCodec.composite(
      BlockPos.STREAM_CODEC, MineActionPayload::mine,
      ByteBufCodecs.VAR_INT, MineActionPayload::action,
      ByteBufCodecs.VAR_INT, MineActionPayload::hits,
      ByteBufCodecs.VAR_INT, MineActionPayload::shots,
      MineActionPayload::new);

    public MineActionPayload(final BlockPos mine, final int action)
    {
        this(mine, action, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
