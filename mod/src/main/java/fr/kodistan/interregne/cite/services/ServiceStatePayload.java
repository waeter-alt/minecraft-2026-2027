package fr.kodistan.interregne.cite.services;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to client: a service window as this player sees it. {@code vendor} tells the screen which service it is
 * (commissaire_priseur: {@code first} is the resale catalogue and {@code second} what the player can sell). Opens the window, or refreshes it
 * after an action with {@code notice} (empty for none; {@code ok} false for a refusal). {@code recent} is what this player
 * just sold here and may buy back, {@code sellAllTotal} what « Tout vendre » would pay now (the quote it must send).
 */
public record ServiceStatePayload(int entity, String vendor, String name, List<Row> first, List<Row> second, String notice, boolean ok,
                                  List<ShopStatePayload.Recent> recent, long sellAllTotal) implements CustomPacketPayload
{
    public ServiceStatePayload(final int entity, final String vendor, final String name, final List<Row> first, final List<Row> second, final String notice, final boolean ok)
    {
        this(entity, vendor, name, first, second, notice, ok, List.of(), 0);
    }

    private static final StreamCodec<io.netty.buffer.ByteBuf, List<Integer>> INTS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list());

    /**
     * One line. {@code stats} are 0 to 100 bars (a horse's speed, jump and health; a worn item's remaining
     * durability), {@code tint} an ARGB colour swatch (a horse's coat) or 0, {@code why} what stops the action apart from money.
     */
    public record Row(int index, ItemStack item, String title, String detail, long price, boolean enabled, String why, List<Integer> stats, int tint)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> STREAM_CODEC = StreamCodec.of(
          (buf, row) -> {
              ByteBufCodecs.VAR_INT.encode(buf, row.index);
              ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, row.item);
              ByteBufCodecs.STRING_UTF8.encode(buf, row.title);
              ByteBufCodecs.STRING_UTF8.encode(buf, row.detail);
              ByteBufCodecs.VAR_LONG.encode(buf, row.price);
              ByteBufCodecs.BOOL.encode(buf, row.enabled);
              ByteBufCodecs.STRING_UTF8.encode(buf, row.why);
              INTS.encode(buf, row.stats);
              ByteBufCodecs.INT.encode(buf, row.tint);
          },
          buf -> new Row(ByteBufCodecs.VAR_INT.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
            INTS.decode(buf), ByteBufCodecs.INT.decode(buf)));
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = Row.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final Type<ServiceStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "cite_service_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServiceStatePayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          ByteBufCodecs.VAR_INT.encode(buf, p.entity);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.vendor);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.name);
          ROWS.encode(buf, p.first);
          ROWS.encode(buf, p.second);
          ByteBufCodecs.STRING_UTF8.encode(buf, p.notice);
          ByteBufCodecs.BOOL.encode(buf, p.ok);
          ShopStatePayload.Recent.LIST_CODEC.encode(buf, p.recent);
          ByteBufCodecs.VAR_LONG.encode(buf, p.sellAllTotal);
      },
      buf -> new ServiceStatePayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
        ROWS.decode(buf), ROWS.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.BOOL.decode(buf),
        ShopStatePayload.Recent.LIST_CODEC.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
