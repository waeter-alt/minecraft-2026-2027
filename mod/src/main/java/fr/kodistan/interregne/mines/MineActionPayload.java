package fr.kodistan.interregne.mines;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, from a mine's, quarry's or Nether mine's hut window: {@link #OPEN} asks for its state, the others
 * change a choice ({@code value} or {@code item}) and answer with the new state.
 */
public record MineActionPayload(int colony, BlockPos hut, int action, int value, String item) implements CustomPacketPayload
{
    public static final int OPEN = 0;
    /** The ore the miner looks for: {@code value} is its {@link OreTarget} ordinal. */
    public static final int ORE = 1;
    /** Keep the stone (mine) or the rock (Nether): {@code value} 1 or 0. */
    public static final int KEEP = 2;
    /** A quarry keeps or throws away {@code item}: {@code value} 1 keeps it. */
    public static final int QUARRY_ITEM = 3;
    /** The Nether destination: {@code value} is its {@link NetherDestination} ordinal. */
    public static final int DESTINATION = 4;
    public static final int DEPART = 5;

    public static final Type<MineActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "mines_reglage"));

    public static final StreamCodec<ByteBuf, MineActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, MineActionPayload::colony,
      BlockPos.STREAM_CODEC, MineActionPayload::hut,
      ByteBufCodecs.VAR_INT, MineActionPayload::action,
      ByteBufCodecs.VAR_INT, MineActionPayload::value,
      ByteBufCodecs.stringUtf8(256), MineActionPayload::item,
      MineActionPayload::new);

    public static MineActionPayload of(final int colony, final BlockPos hut, final int action, final int value)
    {
        return new MineActionPayload(colony, hut, action, value, "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
