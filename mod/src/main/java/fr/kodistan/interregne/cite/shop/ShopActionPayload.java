package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the vendor whose entity id is {@code entity}: {@link #BUY} offer {@code index}, or {@link #SELL}
 * buy-back line {@code index}, {@code count} lots at once (1 for a plain click); {@link #SELL_ALL} every buy-back line the
 * player can fill; {@link #BUY_BACK} the recent sale whose stable id is {@code index}, for {@code quote}, the price the
 * player saw (refused when it is no longer that one).
 */
public record ShopActionPayload(int entity, int action, int index, int count, long quote) implements CustomPacketPayload
{
    public static final int BUY      = 1;
    public static final int SELL     = 2;
    public static final int SELL_ALL = 3;
    public static final int BUY_BACK = 4;

    /** No price seen: what a plain buy or sell sends (the server prices it itself). */
    public static final long NO_QUOTE = -1;

    public ShopActionPayload(final int entity, final int action, final int index)
    {
        this(entity, action, index, 1, NO_QUOTE);
    }

    public static final Type<ShopActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_shop_action"));

    public static final StreamCodec<ByteBuf, ShopActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ShopActionPayload::entity,
      ByteBufCodecs.VAR_INT, ShopActionPayload::action,
      ByteBufCodecs.VAR_INT, ShopActionPayload::index,
      ByteBufCodecs.VAR_INT, ShopActionPayload::count,
      ByteBufCodecs.VAR_LONG, ShopActionPayload::quote,
      ShopActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
