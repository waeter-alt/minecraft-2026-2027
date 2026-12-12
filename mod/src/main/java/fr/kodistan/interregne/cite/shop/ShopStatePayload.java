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
 * refusal). {@code vendor} is the vendor's id, {@code recent} what this player just sold here and may buy back,
 * {@code sellAllTotal} what « Tout vendre » would pay now.
 */
public record ShopStatePayload(int entity, String name, List<Row> offers, List<Row> buyback, String notice, boolean ok, String vendor, List<Recent> recent,
                               long sellAllTotal) implements CustomPacketPayload
{
    public ShopStatePayload(final int entity, final String name, final List<Row> offers, final List<Row> buyback, final String notice, final boolean ok)
    {
        this(entity, name, offers, buyback, notice, ok, "", List.of(), 0);
    }

    /**
     * One line: {@code stock} -1 when it never runs out. {@code service} for a line bought once at a time (a night, a
     * repair), {@code detail} what the vendor says of it for this player (empty for none), {@code restockMinutes} 0 when
     * it never comes back, {@code maxCount} the most lots one click may take.
     */
    public record Row(int index, ItemStack item, long price, int stock, String category, boolean service, String detail, int restockMinutes, int maxCount)
    {
        public Row(final int index, final ItemStack item, final long price, final int stock)
        {
            this(index, item, price, stock, "");
        }

        public Row(final int index, final ItemStack item, final long price, final int stock, final String category)
        {
            this(index, item, price, stock, category, false, "", 0, 64);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.of(
          (buf, row) -> {
              ByteBufCodecs.VAR_INT.encode(buf, row.index);
              ItemStack.STREAM_CODEC.encode(buf, row.item);
              ByteBufCodecs.VAR_LONG.encode(buf, row.price);
              ByteBufCodecs.INT.encode(buf, row.stock);
              ByteBufCodecs.STRING_UTF8.encode(buf, row.category);
              ByteBufCodecs.BOOL.encode(buf, row.service);
              ByteBufCodecs.STRING_UTF8.encode(buf, row.detail);
              ByteBufCodecs.VAR_INT.encode(buf, row.restockMinutes);
              ByteBufCodecs.VAR_INT.encode(buf, row.maxCount);
          },
          buf -> new Row(ByteBufCodecs.VAR_INT.decode(buf), ItemStack.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
            ByteBufCodecs.VAR_INT.decode(buf)));
    }

    /**
     * A recent sale this player may buy back: {@code id} stable (never reused, unlike a place in the list), {@code item}
     * what was sold (count capped at one stack, {@code units} the real number), {@code price} what the player received and
     * pays back.
     */
    public record Recent(int id, ItemStack item, int units, long price)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Recent> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, Recent::id,
          ItemStack.STREAM_CODEC, Recent::item,
          ByteBufCodecs.VAR_INT, Recent::units,
          ByteBufCodecs.VAR_LONG, Recent::price,
          Recent::new);

        public static final StreamCodec<RegistryFriendlyByteBuf, List<Recent>> LIST_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list());
    }

    public static final Type<ShopStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_shop_state"));

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = Row.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopStatePayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          ByteBufCodecs.VAR_INT.encode(buf, p.entity);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.name);
          ROWS.encode(buf, p.offers);
          ROWS.encode(buf, p.buyback);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.notice);
          ByteBufCodecs.BOOL.encode(buf, p.ok);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.vendor);
          Recent.LIST_CODEC.encode(buf, p.recent);
          ByteBufCodecs.VAR_LONG.encode(buf, p.sellAllTotal);
      },
      buf -> new ShopStatePayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ROWS.decode(buf), ROWS.decode(buf),
        ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), Recent.LIST_CODEC.decode(buf),
        ByteBufCodecs.VAR_LONG.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
