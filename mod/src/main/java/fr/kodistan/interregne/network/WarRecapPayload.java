package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/**
 * Server to client, when a war ends (or an alliance breaks): everything the recap screen shows, sent to each online
 * member of both colonies ({@code victory} from the receiver's side). Figures are the whole war's.
 * <p>
 * The winner is the attacker after a {@link #CONQUETE} or a {@link #REDDITION_DEFENSEURE}, the defender after a
 * {@link #REPOUSSEE} or a {@link #REDDITION_ATTAQUANTE}; for {@link #BREAK}, the colony that broke the alliance.
 *
 * @param outcome       how it ended: one of the four outcomes of a war, or {@link #BREAK}
 * @param durationTicks from the troops' departure to the end
 * @param sent          attacking troops engaged
 * @param lost          of those, the ones that never came back
 * @param fallen        defending citizens killed
 * @param shieldTicks   how long nobody may attack the loser, 0 without a shield, or {@link #TUTO}
 * @param aidReceived   allies' soldiers that came to defend the defender (Aide de clan)
 * @param aidFallen     of those, the ones that fell
 * @param caisses       crates taken from the defender and brought home
 */
public record WarRecapPayload(boolean victory, int outcome, String winner, String loser, BannerPatternLayers winnerFlag,
                              BannerPatternLayers loserFlag, long durationTicks, int sent, int lost, int destroyed, long loot,
                              int fallen, long tribute, long influence, long shieldTicks, int aidReceived, int aidFallen, int caisses) implements CustomPacketPayload
{
    public WarRecapPayload(final boolean victory, final int outcome, final String winner, final String loser, final BannerPatternLayers winnerFlag,
                           final BannerPatternLayers loserFlag, final long durationTicks, final int sent, final int lost, final int destroyed,
                           final long loot, final int fallen, final long tribute, final long influence, final long shieldTicks)
    {
        this(victory, outcome, winner, loser, winnerFlag, loserFlag, durationTicks, sent, lost, destroyed, loot, fallen, tribute, influence,
          shieldTicks, 0, 0, 0);
    }

    /** {@code shieldTicks} of a battle lost in the tutorial's war: nothing is lost, and it can be tried again. */
    public static final long TUTO = -1;

    /** The defender's town hall fell. */
    public static final int CONQUETE             = 0;
    /** The attacker's troops all fell, or time ran out. */
    public static final int REPOUSSEE            = 1;
    /** The attacker gave up. */
    public static final int REDDITION_ATTAQUANTE = 2;
    /** The defender gave up. */
    public static final int REDDITION_DEFENSEURE = 3;
    /** An alliance was broken: no war, no figures. */
    public static final int BREAK                = 4;

    public static final Type<WarRecapPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "war_recap"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WarRecapPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.victory());
        buf.writeVarInt(p.outcome());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.winner());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.loser());
        BannerPatternLayers.STREAM_CODEC.encode(buf, p.winnerFlag());
        BannerPatternLayers.STREAM_CODEC.encode(buf, p.loserFlag());
        buf.writeVarLong(p.durationTicks());
        buf.writeVarInt(p.sent());
        buf.writeVarInt(p.lost());
        buf.writeVarInt(p.destroyed());
        buf.writeVarLong(p.loot());
        buf.writeVarInt(p.fallen());
        buf.writeVarLong(p.tribute());
        buf.writeVarLong(p.influence());
        buf.writeVarLong(p.shieldTicks());
        buf.writeVarInt(p.aidReceived());
        buf.writeVarInt(p.aidFallen());
        buf.writeVarInt(p.caisses());
    }, buf -> new WarRecapPayload(buf.readBoolean(), buf.readVarInt(), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
      BannerPatternLayers.STREAM_CODEC.decode(buf), BannerPatternLayers.STREAM_CODEC.decode(buf), buf.readVarLong(),
      buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(),
      buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    /** The same, read later: what is left of the shield now. */
    public WarRecapPayload abri(final long ticks)
    {
        return new WarRecapPayload(victory, outcome, winner, loser, winnerFlag, loserFlag, durationTicks, sent, lost, destroyed, loot, fallen, tribute, influence, ticks,
          aidReceived, aidFallen, caisses);
    }

    /** A war that ended with a winner and a loser (shield, Influence, gold or red tiles). */
    public boolean decisive()
    {
        return outcome != BREAK;
    }

    /** Whether the receiver's colony was the one that attacked. */
    public boolean attacking()
    {
        return victory != fr.kodistan.interregne.politics.WarRules.defenderWins(outcome);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
