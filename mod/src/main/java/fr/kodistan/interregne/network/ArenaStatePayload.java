package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to client, to one arena player: what their PvP HUD shows (mod/docs/mode-pvp.md, 6.1). Sent on each change,
 * never every tick (ArenaHud.push). Durations are ticks left when sent: the client turns them into an end in its own
 * game time on reception, and counts down from there.
 *
 * @param streak       kills in a row
 * @param influence    Influence earned since the entry
 * @param bonuses      active bonuses
 * @param batTicks     ticks left before the bat breaks, 0 without a bat
 * @param batTotalTicks the bat's full duration, for the circle around the crosshair
 * @param kit          id of the current kit
 */
public record ArenaStatePayload(int streak, long influence, List<Bonus> bonuses, int batTicks, int batTotalTicks, String kit) implements CustomPacketPayload
{
    /**
     * @param type       hate, bond, rage, bouclier
     * @param ticks      ticks left
     * @param totalTicks full duration
     */
    public record Bonus(String type, int ticks, int totalTicks)
    {
        public static final StreamCodec<ByteBuf, Bonus> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.STRING_UTF8, Bonus::type,
          ByteBufCodecs.VAR_INT, Bonus::ticks,
          ByteBufCodecs.VAR_INT, Bonus::totalTicks,
          Bonus::new);
    }

    public static final ArenaStatePayload EMPTY = new ArenaStatePayload(0, 0, List.of(), 0, 0, "");

    public static final Type<ArenaStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_state"));

    public static final StreamCodec<ByteBuf, ArenaStatePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.streak());
        ByteBufCodecs.VAR_LONG.encode(buf, p.influence());
        Bonus.STREAM_CODEC.apply(ByteBufCodecs.list(16)).encode(buf, p.bonuses());
        ByteBufCodecs.VAR_INT.encode(buf, p.batTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.batTotalTicks());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.kit());
    }, buf -> new ArenaStatePayload(ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_LONG.decode(buf), Bonus.STREAM_CODEC.apply(ByteBufCodecs.list(16)).decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

    public ArenaStatePayload
    {
        bonuses = List.copyOf(bonuses);
    }

    /**
     * The shape the capture demos outside arenes-retours-2 T4 still write (AirdropShots, BatShots, CommonShots,
     * ObjectiveShots, PickupShots, SafeZoneShots): the first four values were the ammunition, gone, and are ignored.
     * To delete once those demos use the constructor above.
     */
    @Deprecated
    public ArenaStatePayload(final String unusedItem, final int unusedCount, final int unusedCap, final boolean unusedRecharge, final int streak,
      final long influence, final List<Bonus> bonuses, final int batTicks, final int batTotalTicks, final String kit)
    {
        this(streak, influence, bonuses, batTicks, batTotalTicks, kit);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
