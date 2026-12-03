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
 * @param ammoItem     item id of the kit's ammunition (runes, arrows), empty without one
 * @param ammo         how many the player carries
 * @param ammoCap      the kit's cap
 * @param recharge     a melee kit: no ammunition, crystals shorten the skills' cooldowns
 * @param streak       kills in a row
 * @param influence    Influence earned since the entry
 * @param bonuses      active bonuses
 * @param batTicks     ticks left before the bat breaks, 0 without a bat
 * @param batTotalTicks the bat's full duration, for the circle around the crosshair
 * @param kit          id of the current kit
 */
public record ArenaStatePayload(String ammoItem, int ammo, int ammoCap, boolean recharge, int streak, long influence,
  List<Bonus> bonuses, int batTicks, int batTotalTicks, String kit) implements CustomPacketPayload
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

    public static final ArenaStatePayload EMPTY = new ArenaStatePayload("", 0, 0, false, 0, 0, List.of(), 0, 0, "");

    public static final Type<ArenaStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_state"));

    public static final StreamCodec<ByteBuf, ArenaStatePayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.STRING_UTF8.encode(buf, p.ammoItem());
        ByteBufCodecs.VAR_INT.encode(buf, p.ammo());
        ByteBufCodecs.VAR_INT.encode(buf, p.ammoCap());
        ByteBufCodecs.BOOL.encode(buf, p.recharge());
        ByteBufCodecs.VAR_INT.encode(buf, p.streak());
        ByteBufCodecs.VAR_LONG.encode(buf, p.influence());
        Bonus.STREAM_CODEC.apply(ByteBufCodecs.list(16)).encode(buf, p.bonuses());
        ByteBufCodecs.VAR_INT.encode(buf, p.batTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.batTotalTicks());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.kit());
    }, buf -> new ArenaStatePayload(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_LONG.decode(buf), Bonus.STREAM_CODEC.apply(ByteBufCodecs.list(16)).decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

    public ArenaStatePayload
    {
        bonuses = List.copyOf(bonuses);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
