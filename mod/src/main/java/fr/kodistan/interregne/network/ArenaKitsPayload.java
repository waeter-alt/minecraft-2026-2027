package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server to client: opens the kit menu (mod/docs/mode-pvp.md, 4.2), from the respawn screen or the counter clerk.
 *
 * @param kits          the kits on sale, in display order
 * @param owned         ids of the kits bought for this session (the base kit is always owned)
 * @param current       id of the kit the player has, or will have at the respawn
 * @param balance       the player's Influence
 * @param context       where the menu was opened from
 * @param windowTicks   ticks left to choose: the respawn countdown, or the counter window
 * @param cooldownTicks ticks before a change at the counter is allowed again, 0 when it is
 * @param leaveTicks    « Quitter l'arène »: -1 when the menu does not offer it (respawn), else the ticks before the rule of
 *                      /arene quitter allows it (after a hit), 0 when it does
 */
public record ArenaKitsPayload(List<Kit> kits, List<String> owned, String current, long balance, Context context,
  int windowTicks, int cooldownTicks, int leaveTicks) implements CustomPacketPayload
{
    public enum Context
    {
        RESPAWN, VENDOR
    }

    /**
     * @param id       file id (data/interregne/arene_kit/&lt;id&gt;.json)
     * @param name     display name
     * @param icon     the class icon
     * @param price    Influence, 0 for a free kit
     * @param items    3 to 5 main items, shown on the card
         */
    public record Kit(String id, String name, ItemStack icon, int price, List<ItemStack> items)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Kit> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.STRING_UTF8, Kit::id,
          ByteBufCodecs.STRING_UTF8, Kit::name,
          ItemStack.OPTIONAL_STREAM_CODEC, Kit::icon,
          ByteBufCodecs.VAR_INT, Kit::price,
          ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(8)), Kit::items,
          Kit::new);
    }

    public static final Type<ArenaKitsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_kits"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ArenaKitsPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        Kit.STREAM_CODEC.apply(ByteBufCodecs.list(64)).encode(buf, p.kits());
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)).encode(buf, p.owned());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.current());
        ByteBufCodecs.VAR_LONG.encode(buf, p.balance());
        ByteBufCodecs.VAR_INT.encode(buf, p.context().ordinal());
        ByteBufCodecs.VAR_INT.encode(buf, p.windowTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.cooldownTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.leaveTicks());
    }, buf -> new ArenaKitsPayload(Kit.STREAM_CODEC.apply(ByteBufCodecs.list(64)).decode(buf),
      ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)).decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
      ByteBufCodecs.VAR_LONG.decode(buf), Context.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Context.values().length)],
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    /** Why « Quitter l'arène » is refused for {@code seconds} more after a hit: the server's answer and the menu's tooltip. */
    public static String leaveLocked(final int seconds)
    {
        return "Tu viens d'être frappé : pas de fuite en plein combat (encore " + seconds + " s).";
    }

    public ArenaKitsPayload
    {
        kits = List.copyOf(kits);
        owned = List.copyOf(owned);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
