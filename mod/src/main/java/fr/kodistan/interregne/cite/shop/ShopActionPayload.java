package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, at the vendor whose entity id is {@code entity}: {@link #BUY} offer {@code index} once, or
 * {@link #SELL} buy-back line {@code index} once.
 */
public record ShopActionPayload(int entity, int action, int index) implements CustomPacketPayload
{
    public static final int BUY  = 1;
    public static final int SELL = 2;

    public static final Type<ShopActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_shop_action"));

    public static final StreamCodec<ByteBuf, ShopActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ShopActionPayload::entity,
      ByteBufCodecs.VAR_INT, ShopActionPayload::action,
      ByteBufCodecs.VAR_INT, ShopActionPayload::index,
      ShopActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
