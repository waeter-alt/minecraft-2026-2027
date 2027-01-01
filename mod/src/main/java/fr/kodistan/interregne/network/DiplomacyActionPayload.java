package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server: a move from {@code colony} toward {@code target} (or, for a refresh, just a request for the colonies
 * list as this colony sees it). An attack carries its troops and prices: {@link AttaquerPayload}.
 */
public record DiplomacyActionPayload(int colony, int action, int target) implements CustomPacketPayload
{
    public static final int REFRESH = 0;
    public static final int PROPOSE = 1;
    public static final int ACCEPT = 2;
    /** Refuses a received proposal. */
    public static final int REFUSE = 3;
    public static final int BREAK = 4;
    /** Loses the war between the two, whoever attacks. */
    public static final int SE_RENDRE = 5;
    /** Pays to fill this colony's contingent for an ally back up (Aide de clan). */
    public static final int REFILL_AID = 6;
    /** Pays to trace the trade road to an ally that has none (« Tracer la route », see {@code AllianceRoad#request}). */
    public static final int TRACE_ROAD = 7;

    public static final Type<DiplomacyActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "diplomacy_action"));

    public static final StreamCodec<ByteBuf, DiplomacyActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, DiplomacyActionPayload::colony,
      ByteBufCodecs.VAR_INT, DiplomacyActionPayload::action,
      ByteBufCodecs.VAR_INT, DiplomacyActionPayload::target,
      DiplomacyActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
