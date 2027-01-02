package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Server to client, to everyone in the arena dimension: something happened in the game. The client picks the line of the
 * kill feed, the announcement and its variant. {@code KILL} is every death (without a killer when nobody gets credit:
 * {@code killer} is then {@link #NOBODY}); {@code FIRST_BLOOD} and {@code SHUTDOWN} come with the kill that earned them.
 * {@code AIRDROP} announces a crate about to fall, or a chest about to come out of the ground (nobody on either side: see
 * {@link #airdrop(boolean)}).
 *
 * @param killerColony colony of the killer or the victim, -1 without one
 * @param streak       the killer's kills in a row after this kill (0 when the kill did not count for it)
 * @param multiKill    0, or 2 to 5 (double to penta)
 * @param reinforcement the killing blow came from a soldier of the killer's
 * @param paid          the kill paid the Influence (false for an idle, repeated or same-address kill: shown, not rewarded)
 */
public record ArenaEventPayload(Kind kind, UUID killer, String killerName, int killerColony, UUID victim, String victimName,
  int victimColony, int streak, int multiKill, boolean reinforcement, boolean paid) implements CustomPacketPayload
{
    /**
     * Sent by its rank: new kinds go at the end only. The lots 5 to 8 ones: {@code OBJECTIVE} (an objective taken: the
     * killer fields are who took it, {@code victimName} the objective's id), {@code BOUNTY} (the leader with a bounty
     * killed: killer and victim as for a kill), {@code EVENT} (a periodic event announced: nobody, {@code victimName} the
     * event's id), {@code TRAP_KILL} (a kill by a trap: the killer pulled the lever). {@code MINUIT}: the arena changes at
     * midnight and sends everyone home (nobody, see {@link #secondsToMidnight()}).
     */
    public enum Kind
    {
        KILL, FIRST_BLOOD, SHUTDOWN, AIRDROP, OBJECTIVE, BOUNTY, EVENT, TRAP_KILL, MINUIT
    }

    public static final UUID NOBODY = new UUID(0, 0);

    public static final Type<ArenaEventPayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_event"));

    public static final StreamCodec<ByteBuf, ArenaEventPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.kind().ordinal());
        UUIDUtil.STREAM_CODEC.encode(buf, p.killer());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.killerName());
        ByteBufCodecs.VAR_INT.encode(buf, p.killerColony());
        UUIDUtil.STREAM_CODEC.encode(buf, p.victim());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.victimName());
        ByteBufCodecs.VAR_INT.encode(buf, p.victimColony());
        ByteBufCodecs.VAR_INT.encode(buf, p.streak());
        ByteBufCodecs.VAR_INT.encode(buf, p.multiKill());
        ByteBufCodecs.BOOL.encode(buf, p.reinforcement());
        ByteBufCodecs.BOOL.encode(buf, p.paid());
    }, buf -> new ArenaEventPayload(Kind.values()[Math.floorMod(ByteBufCodecs.VAR_INT.decode(buf), Kind.values().length)],
      UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
      ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.BOOL.decode(buf),
      ByteBufCodecs.BOOL.decode(buf)));

    /** {@code victimName} of an {@code AIRDROP} whose chest comes out of the ground (closed arenas). */
    public static final String FROM_GROUND = "sol";

    /** A crate is about to fall or a chest to come out: the announcement only, no player in it. */
    public static ArenaEventPayload airdrop(final boolean fromGround)
    {
        return new ArenaEventPayload(Kind.AIRDROP, NOBODY, "", -1, NOBODY, fromGround ? FROM_GROUND : "", -1, 0, 0, false, false);
    }

    /** An objective taken by {@code who} ({@code what}: the objective's id, in {@code victimName}). */
    public static ArenaEventPayload objective(final UUID who, final String whoName, final int whoColony, final String what)
    {
        return new ArenaEventPayload(Kind.OBJECTIVE, who, whoName, whoColony, NOBODY, what, -1, 0, 0, false, true);
    }

    /** A periodic event announced to the arena ({@code id} in {@code victimName}). */
    public static ArenaEventPayload event(final String id)
    {
        return new ArenaEventPayload(Kind.EVENT, NOBODY, "", -1, NOBODY, id, -1, 0, 0, false, false);
    }

    /** The day ends in {@code seconds}: the arena changes and everyone inside is sent home. */
    public static ArenaEventPayload midnight(final int seconds)
    {
        return new ArenaEventPayload(Kind.MINUIT, NOBODY, "", -1, NOBODY, Integer.toString(seconds), -1, 0, 0, false, false);
    }

    /** Seconds left before midnight when a {@code MINUIT} was sent. */
    public int secondsToMidnight()
    {
        return kind == Kind.MINUIT ? Integer.parseInt(victimName) : 0;
    }

    /** What an {@code OBJECTIVE} or {@code EVENT} is about: the objective's or the event's id. */
    public String subject()
    {
        return victimName;
    }

    public boolean hasKiller()
    {
        return !NOBODY.equals(killer);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
