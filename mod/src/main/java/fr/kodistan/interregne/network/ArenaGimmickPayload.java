package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server to one arena player: the state of the lots 5 to 8 features as they see it (mod/docs/arenes-gameplay.md,
 * 2.5), sent at each change and at most once a second during a capture. The countdowns are run on by the client
 * between two packets.
 *
 * @param arena         the open arena
 * @param event         the periodic event running, empty at rest
 * @param phase         {@link #WARNING}, {@link #ACTIVE}, or {@link #REST}
 * @param ticksLeft     ticks before the next phase of the event
 * @param phaseTicks    the whole length of that phase
 * @param objectives    the objectives active now
 * @param bounty        the player with a bounty on their head, {@link Bounty#NONE} without one
 * @param safeZoneTicks ticks before the player is thrown out of their safe zone, -1 when not in one
 * @param safeZoneTotal the whole stay allowed in it (for the bar), 0 when not in one
 * @param extra         what a gimmick tells its own client parts (golden door, carrier of the Flame…), empty by default
 */
public record ArenaGimmickPayload(String arena, String event, int phase, int ticksLeft, int phaseTicks, List<Objective> objectives,
  Bounty bounty, int safeZoneTicks, int safeZoneTotal, CompoundTag extra) implements CustomPacketPayload
{
    public static final int REST = -1;
    public static final int WARNING = 0;
    public static final int ACTIVE = 1;

    /**
     * One objective as the player sees it.
     *
     * @param progress     capture or hold, 0 to 1
     * @param holderColony the colony that holds it or carries it, -1 for nobody
     * @param holderName   who carries it (relic), or the colony's name, empty for nobody
     * @param contested    two sides in the hill: the bar is frozen
     * @param unpaid       a capture now would pay this player nothing (no opponent, or idle)
     */
    public record Objective(String id, String type, Vec3 pos, float progress, int holderColony, String holderName, boolean contested,
      boolean unpaid)
    {
        static final StreamCodec<ByteBuf, Objective> STREAM_CODEC = StreamCodec.of((buf, o) -> {
            ByteBufCodecs.STRING_UTF8.encode(buf, o.id());
            ByteBufCodecs.STRING_UTF8.encode(buf, o.type());
            vec(buf, o.pos());
            ByteBufCodecs.FLOAT.encode(buf, o.progress());
            ByteBufCodecs.VAR_INT.encode(buf, o.holderColony());
            ByteBufCodecs.STRING_UTF8.encode(buf, o.holderName());
            ByteBufCodecs.BOOL.encode(buf, o.contested());
            ByteBufCodecs.BOOL.encode(buf, o.unpaid());
        }, buf -> new Objective(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), vec(buf),
          ByteBufCodecs.FLOAT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
          ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.BOOL.decode(buf)));
    }

    /** The leader with a bounty: who, their series, where (for the arrow at the edge of the screen). */
    public record Bounty(UUID player, String name, int streak, int colony, Vec3 pos)
    {
        public static final Bounty NONE = new Bounty(ArenaEventPayload.NOBODY, "", 0, -1, Vec3.ZERO);

        public boolean present()
        {
            return !ArenaEventPayload.NOBODY.equals(player);
        }

        static final StreamCodec<ByteBuf, Bounty> STREAM_CODEC = StreamCodec.of((buf, b) -> {
            UUIDUtil.STREAM_CODEC.encode(buf, b.player());
            ByteBufCodecs.STRING_UTF8.encode(buf, b.name());
            ByteBufCodecs.VAR_INT.encode(buf, b.streak());
            ByteBufCodecs.VAR_INT.encode(buf, b.colony());
            vec(buf, b.pos());
        }, buf -> new Bounty(UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
          ByteBufCodecs.VAR_INT.decode(buf), vec(buf)));
    }

    public static final Type<ArenaGimmickPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_gimmick"));

    public static final StreamCodec<ByteBuf, ArenaGimmickPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.STRING_UTF8.encode(buf, p.arena());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.event());
        ByteBufCodecs.VAR_INT.encode(buf, p.phase());
        ByteBufCodecs.VAR_INT.encode(buf, p.ticksLeft());
        ByteBufCodecs.VAR_INT.encode(buf, p.phaseTicks());
        Objective.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, p.objectives());
        Bounty.STREAM_CODEC.encode(buf, p.bounty());
        ByteBufCodecs.VAR_INT.encode(buf, p.safeZoneTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.safeZoneTotal());
        ByteBufCodecs.COMPOUND_TAG.encode(buf, p.extra());
    }, buf -> new ArenaGimmickPayload(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      Objective.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf), Bounty.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.COMPOUND_TAG.decode(buf)));

    /** Nothing to show: no event, no objective, no bounty, out of the safe zones. */
    public static ArenaGimmickPayload empty(final String arena)
    {
        return new ArenaGimmickPayload(arena, "", REST, 0, 0, List.of(), Bounty.NONE, -1, 0, new CompoundTag());
    }

    public boolean eventRunning()
    {
        return phase != REST && !event.isEmpty();
    }

    public boolean inSafeZone()
    {
        return safeZoneTicks >= 0;
    }

    private static void vec(final ByteBuf buf, final Vec3 v)
    {
        ByteBufCodecs.DOUBLE.encode(buf, v.x);
        ByteBufCodecs.DOUBLE.encode(buf, v.y);
        ByteBufCodecs.DOUBLE.encode(buf, v.z);
    }

    private static Vec3 vec(final ByteBuf buf)
    {
        return new Vec3(ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf));
    }

    /**
     * What the server side fills for one player before it is sent: each feature adds its part through
     * {@code ArenaEvents.addStateProvider}.
     */
    public static final class Builder
    {
        public final String arena;
        public String event = "";
        public int phase = REST;
        public int ticksLeft;
        public int phaseTicks;
        public final List<Objective> objectives = new ArrayList<>();
        public Bounty bounty = Bounty.NONE;
        public int safeZoneTicks = -1;
        public int safeZoneTotal;
        public final CompoundTag extra = new CompoundTag();

        public Builder(final String arena)
        {
            this.arena = arena;
        }

        public ArenaGimmickPayload build()
        {
            return new ArenaGimmickPayload(arena, event, phase, ticksLeft, phaseTicks, List.copyOf(objectives), bounty, safeZoneTicks,
              safeZoneTotal, extra.copy());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
