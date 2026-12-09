package fr.kodistan.interregne.cite.shop;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to client: a vendor's shop as this player sees it (prices after the vendor's behaviour, stock left). Opens
 * the shop window, or refreshes it after a purchase with {@code notice} (empty for none; {@code ok} false for a
 * refusal).
 */
public record ShopStatePayload(int entity, String name, List<Row> offers, List<Row> buyback, String notice, boolean ok) implements CustomPacketPayload
{
    /**
     * One line: {@code stock} -1 when it never runs out.
     */
    public record Row(int index, ItemStack item, long price, int stock, String category)
    {
        public Row(final int index, final ItemStack item, final long price, final int stock)
        {
            this(index, item, price, stock, "");
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, Row::index,
          ItemStack.STREAM_CODEC, Row::item,
          ByteBufCodecs.VAR_LONG, Row::price,
          ByteBufCodecs.INT, Row::stock,
          ByteBufCodecs.STRING_UTF8, Row::category,
          Row::new);
    }

    public static final Type<ShopStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_shop_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ShopStatePayload::entity,
      ByteBufCodecs.STRING_UTF8, ShopStatePayload::name,
      Row.STREAM_CODEC.apply(ByteBufCodecs.list()), ShopStatePayload::offers,
      Row.STREAM_CODEC.apply(ByteBufCodecs.list()), ShopStatePayload::buyback,
      ByteBufCodecs.STRING_UTF8, ShopStatePayload::notice,
      ByteBufCodecs.BOOL, ShopStatePayload::ok,
      ShopStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
