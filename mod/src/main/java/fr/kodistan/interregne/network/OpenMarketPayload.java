package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to client: open (or refresh) the window of the Entrepôts de la Couronne. Arrays are indexed by crate ordinal.
 * {@code cite} for the counter inside the city, paid by carried gold then the Imperial Bank, which the client already
 * knows; otherwise {@code purse} is what pays on a dock, regional treasury and carried gold together.
 */
public record OpenMarketPayload(BlockPos market, int[] buy, int[] sell, int[] stock, int[] carried, long purse, boolean cite) implements CustomPacketPayload
{
    public static final Type<OpenMarketPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "open_market"));

    public static final StreamCodec<FriendlyByteBuf, OpenMarketPayload> STREAM_CODEC = StreamCodec.ofMember(OpenMarketPayload::write, OpenMarketPayload::read);

    private static OpenMarketPayload read(final FriendlyByteBuf buf)
    {
        return new OpenMarketPayload(buf.readBlockPos(), buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarIntArray(), buf.readVarLong(),
          buf.readBoolean());
    }

    private void write(final FriendlyByteBuf buf)
    {
        buf.writeBlockPos(market);
        buf.writeVarIntArray(buy);
        buf.writeVarIntArray(sell);
        buf.writeVarIntArray(stock);
        buf.writeVarIntArray(carried);
        buf.writeVarLong(purse);
        buf.writeBoolean(cite);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
